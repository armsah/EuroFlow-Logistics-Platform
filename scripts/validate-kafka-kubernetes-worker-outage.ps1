$ErrorActionPreference = "Stop"

$Context = "kind-euroflow-ha"
$Namespace = "euroflow"
$Bootstrap = "kafka-0.kafka.euroflow.svc.cluster.local:29092,kafka-1.kafka.euroflow.svc.cluster.local:29092,kafka-2.kafka.euroflow.svc.cluster.local:29092"
$Topic = "euroflow.ha.verification"
$Message = "worker-outage-" + [guid]::NewGuid().ToString("N")

function Invoke-Kafka {
    param(
        [string]$Pod,
        [string]$Tool,
        [string[]]$Arguments,
        [string]$InputText
    )

    $Previous = $ErrorActionPreference

    try {
        $ErrorActionPreference = "Continue"

        if ($InputText) {
            $Output = $InputText |
                kubectl --context $Context -n $Namespace `
                    exec -i $Pod -- `
                    "/opt/kafka/bin/$Tool" @Arguments 2>&1
        }
        else {
            $Output = kubectl --context $Context -n $Namespace `
                exec $Pod -- `
                "/opt/kafka/bin/$Tool" @Arguments 2>&1
        }

        $Code = $LASTEXITCODE
    }
    finally {
        $ErrorActionPreference = $Previous
    }

    return @{
        Code = $Code
        Text = ($Output -join "`n")
    }
}

function Get-Quorum {
    Invoke-Kafka "kafka-admin" `
        "kafka-metadata-quorum.sh" @(
            "--bootstrap-server", $Bootstrap,
            "--command-config", "/run/kafka-client/client.properties",
            "describe", "--status"
        )
}

function Get-Leader {
    param([string]$Text)

    $Match = [regex]::Match(
        $Text,
        '(?m)^LeaderId:\s+([123])\s*$'
    )

    if (-not $Match.Success) {
        throw "Controller leader unavailable."
    }

    return [int]$Match.Groups[1].Value
}

function Get-TopicState {
    Invoke-Kafka "kafka-admin" `
        "kafka-topics.sh" @(
            "--bootstrap-server", $Bootstrap,
            "--command-config", "/run/kafka-client/client.properties",
            "--describe", "--topic", $Topic
        )
}

function Wait-Replication {
    param(
        [int]$Expected,
        [int]$Excluded = 0
    )

    $Deadline = (Get-Date).AddSeconds(240)

    do {
        $Result = Get-TopicState

        if ($Result.Code -eq 0) {

            $Partitions = @(
                $Result.Text -split "`n" |
                    Where-Object {
                        $_ -match 'Partition:\s+\d+'
                    }
            )

            $Valid = 0

            foreach ($Partition in $Partitions) {

                $Match = [regex]::Match(
                    $Partition,
                    'Isr:\s+([0-9,]+)'
                )

                if (-not $Match.Success) {
                    continue
                }

                $Ids = @(
                    $Match.Groups[1].Value.Split(',') |
                        Sort-Object -Unique
                )

                if (
                    $Ids.Count -eq $Expected -and
                    ($Excluded -eq 0 -or
                     $Ids -notcontains "$Excluded")
                ) {
                    $Valid++
                }
            }

            if (
                $Partitions.Count -eq 3 -and
                $Valid -eq 3 -and
                $Result.Text -match 'ReplicationFactor:\s+3'
            ) {
                Write-Host "PASS: $Expected in-sync replicas per partition" `
                    -ForegroundColor Green

                return
            }
        }

        Start-Sleep -Seconds 5

    } while ((Get-Date) -lt $Deadline)

    throw "Expected replication state was not reached."
}

function Assert-Message {
    param([string]$Expected)

    $Result = Invoke-Kafka "kafka-verification" `
        "kafka-console-consumer.sh" @(
            "--bootstrap-server", $Bootstrap,
            "--consumer.config", "/run/kafka-client/client.properties",
            "--topic", $Topic,
            "--group", ("ha-test-" + [guid]::NewGuid().ToString("N")),
            "--from-beginning",
            "--timeout-ms", "20000"
        )

    if ($Result.Text -notmatch [regex]::Escape($Expected)) {
        throw "Expected message not consumed."
    }
}

$Initial = Get-Quorum

if ($Initial.Code -ne 0) {
    throw "Initial quorum inspection failed."
}

$Leader = Get-Leader $Initial.Text

$RawPods = kubectl --context $Context -n $Namespace `
    get pods -o json

if ($LASTEXITCODE -ne 0) {
    throw "Pod inspection failed."
}

$Pods = ($RawPods -join "`n") | ConvertFrom-Json

$Admin = $Pods.items | Where-Object {
    $_.metadata.name -eq "kafka-admin"
}

$Verifier = $Pods.items | Where-Object {
    $_.metadata.name -eq "kafka-verification"
}

if (-not $Admin -or -not $Verifier) {
    throw "Required verification clients are missing."
}

$Brokers = @(
    $Pods.items | Where-Object {
        $_.metadata.labels.app -eq "kafka"
    }
)

if ($Brokers.Count -ne 3) {
    throw "Expected three Kafka brokers."
}

$Candidates = @(
    $Brokers | Where-Object {
        $_.spec.nodeName -ne $Admin.spec.nodeName -and
        $_.spec.nodeName -ne $Verifier.spec.nodeName
    }
)

$Target = $Candidates | Where-Object {
    $_.metadata.labels."broker-identity" -eq ("kafka-" + ($Leader - 1))
} | Select-Object -First 1

if (-not $Target) {
    $Target = $Candidates | Select-Object -First 1
}

if (-not $Target) {
    throw "No worker can be interrupted safely."
}

$Worker = $Target.spec.nodeName
$FailedBroker = $Target.metadata.name
$FailedId = [int]($Target.metadata.labels."broker-identity".Split('-')[-1]) + 1

if ($Worker -notmatch '^euroflow-ha-worker[0-9]*$') {
    throw "Unexpected worker identity: $Worker"
}

$Running = docker inspect `
    --format '{{.State.Running}}' $Worker

if ($LASTEXITCODE -ne 0 -or $Running -ne "true") {
    throw "Target worker is not running."
}

Wait-Replication 3

Write-Host "`n=== SUSTAINED WORKER OUTAGE ===" `
    -ForegroundColor Cyan

Write-Host "Target worker: $Worker"
Write-Host "Target broker: $FailedBroker"
Write-Host "Initial controller: $Leader"

try {
    docker stop $Worker

    if ($LASTEXITCODE -ne 0) {
        throw "Worker interruption failed."
    }

    $Deadline = (Get-Date).AddSeconds(180)
    $Ready = $false

    do {
        $Current = Get-Quorum

        if ($Current.Code -eq 0) {

            $Match = [regex]::Match(
                $Current.Text,
                '(?m)^LeaderId:\s+([123])\s*$'
            )

            if ($Match.Success) {
                $CurrentLeader = [int]$Match.Groups[1].Value

                if ($CurrentLeader -ne $FailedId) {
                    $Ready = $true
                    break
                }
            }
        }

        Start-Sleep -Seconds 5

    } while ((Get-Date) -lt $Deadline)

    if (-not $Ready) {
        throw "Surviving controller quorum unavailable."
    }

    Write-Host "PASS: Surviving controller quorum" `
        -ForegroundColor Green

    Write-Host "Controller: $Leader -> $CurrentLeader"

    Wait-Replication 2 $FailedId

    $Produced = Invoke-Kafka "kafka-verification" `
        "kafka-console-producer.sh" @(
            "--bootstrap-server", $Bootstrap,
            "--producer.config", "/run/kafka-client/client.properties",
            "--topic", $Topic,
            "--producer-property", "acks=all",
            "--producer-property", "enable.idempotence=true",
            "--producer-property", "delivery.timeout.ms=60000"
        ) $Message

    if (
        $Produced.Code -ne 0 -or
        $Produced.Text -match 'Error when sending message|AuthorizationException|TimeoutException'
    ) {
        throw "Message production during worker outage failed."
    }

    Assert-Message $Message

    $Running = docker inspect `
        --format '{{.State.Running}}' $Worker

    if ($LASTEXITCODE -ne 0 -or $Running -ne "false") {
        throw "Worker outage was not sustained."
    }

    Write-Host "PASS: Authenticated production during sustained outage" `
        -ForegroundColor Green

    Write-Host "PASS: Authenticated consumption during sustained outage" `
        -ForegroundColor Green

    Write-Host "PASS: Worker remained offline throughout messaging" `
        -ForegroundColor Green
}
finally {
    Write-Host "`n=== RESTORING WORKER ===" `
        -ForegroundColor Cyan

    docker start $Worker

    if ($LASTEXITCODE -ne 0) {
        throw "Worker recovery failed: $Worker"
    }

    kubectl --context $Context wait `
        --for=condition=Ready "node/$Worker" `
        --timeout=300s

    if ($LASTEXITCODE -ne 0) {
        throw "Worker readiness recovery failed."
    }
}

kubectl --context $Context -n $Namespace `
    rollout status deployment --timeout=300s

if ($LASTEXITCODE -ne 0) {
    throw "Kafka recovery failed."
}

Wait-Replication 3

Assert-Message $Message

Write-Host "PASS: Message retained after worker recovery" `
    -ForegroundColor Green

kubectl --context $Context -n $Namespace get pods -o wide

kubectl --context $Context -n $Namespace get pvc

Write-Host "SUSTAINED KUBERNETES WORKER OUTAGE VALIDATION PASSED" `
    -ForegroundColor Green