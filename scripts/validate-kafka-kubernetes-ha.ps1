param(
    [string]$Context = "kind-euroflow-ha"
)

$ErrorActionPreference = "Stop"

if ($Context -ne "kind-euroflow-ha") {
    throw "Only the isolated local verification cluster is supported."
}

$Namespace = "euroflow"

$Bootstrap = "kafka-0.kafka.euroflow.svc.cluster.local:29092,kafka-1.kafka.euroflow.svc.cluster.local:29092,kafka-2.kafka.euroflow.svc.cluster.local:29092"

$Topic = "euroflow.ha.verification"

$RunId = [guid]::NewGuid().ToString("N")

$Baseline = "baseline-$RunId"
$DuringFailure = "during-failure-$RunId"
$AfterRecovery = "after-recovery-$RunId"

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

function Assert-Success {
    param($Result, [string]$Operation)

    if ($Result.Code -ne 0) {
        Write-Host $Result.Text
        throw "$Operation failed."
    }
}

function Get-Quorum {

    $Result = Invoke-Kafka "kafka-admin" `
        "kafka-metadata-quorum.sh" @(
            "--bootstrap-server", $Bootstrap,
            "--command-config", "/run/kafka-client/client.properties",
            "describe", "--status"
        )

    Assert-Success $Result "Controller quorum inspection"

    return $Result.Text
}

function Wait-FullReplication {

    $Deadline = (Get-Date).AddSeconds(240)

    do {
        $Result = Invoke-Kafka "kafka-admin" `
            "kafka-topics.sh" @(
                "--bootstrap-server", $Bootstrap,
                "--command-config", "/run/kafka-client/client.properties",
                "--describe", "--topic", $Topic
            )

        if ($Result.Code -eq 0) {

            $Partitions = @(
                $Result.Text -split "`n" |
                    Where-Object {
                        $_ -match 'Partition:\s+\d+'
                    }
            )

            $Complete = @(
                $Partitions |
                    Where-Object {
                        $_ -match 'Isr:\s+[123],[123],[123](?:\s|$)'
                    }
            )

            if (
                $Partitions.Count -eq 3 -and
                $Complete.Count -eq 3 -and
                $Result.Text -match 'ReplicationFactor:\s+3'
            ) {
                Write-Host "PASS: RF3 and three in-sync replicas" `
                    -ForegroundColor Green

                return
            }
        }

        Start-Sleep -Seconds 5

    } while ((Get-Date) -lt $Deadline)

    throw "Full topic replication was not restored."
}

function Send-Message {
    param([string]$Message)

    $Result = Invoke-Kafka "kafka-verification" `
        "kafka-console-producer.sh" @(
            "--bootstrap-server", $Bootstrap,
            "--producer.config", "/run/kafka-client/client.properties",
            "--topic", $Topic,
            "--producer-property", "acks=all",
            "--producer-property", "enable.idempotence=true",
            "--producer-property", "delivery.timeout.ms=60000"
        ) $Message

    Assert-Success $Result "Authenticated message production"
}

function Assert-Messages {
    param([string[]]$Expected)

    $Group = "ha-test-" + [guid]::NewGuid().ToString("N")

    $Result = Invoke-Kafka "kafka-verification" `
        "kafka-console-consumer.sh" @(
            "--bootstrap-server", $Bootstrap,
            "--consumer.config", "/run/kafka-client/client.properties",
            "--topic", $Topic,
            "--group", $Group,
            "--from-beginning",
            "--timeout-ms", "20000"
        )

    foreach ($Message in $Expected) {
        if ($Result.Text -notmatch [regex]::Escape($Message)) {
            throw "Expected message missing: $Message"
        }
    }

    Write-Host "PASS: Expected messages consumed" `
        -ForegroundColor Green
}

$Pods = kubectl --context $Context -n $Namespace `
    get pods -l app=kafka -o json |
    ConvertFrom-Json

$Nodes = @(
    $Pods.items |
        ForEach-Object { $_.spec.nodeName } |
        Sort-Object -Unique
)

if ($Pods.items.Count -ne 3 -or $Nodes.Count -ne 3) {
    throw "Kafka brokers are not distributed across three nodes."
}

Write-Host "PASS: Three independent Kubernetes worker nodes" `
    -ForegroundColor Green

$Quorum = Get-Quorum

Write-Host $Quorum

$LeaderMatch = [regex]::Match(
    $Quorum,
    '(?m)^LeaderId:\s+([123])\s*$'
)

$VoterMatch = [regex]::Match(
    $Quorum,
    '(?m)^CurrentVoters:\s+(.+)$'
)

if (-not $LeaderMatch.Success -or -not $VoterMatch.Success) {
    throw "Invalid controller quorum."
}

$Voters = ConvertFrom-Json -InputObject $VoterMatch.Groups[1].Value

$VoterIds = @(
    $Voters | ForEach-Object {
        [int]$_.id
    } | Sort-Object -Unique
)

if (
    $VoterIds.Count -ne 3 -or
    $VoterIds -notcontains 1 -or
    $VoterIds -notcontains 2 -or
    $VoterIds -notcontains 3
) {
    throw "Unexpected controller voters: $($VoterIds -join ',')"
}

Write-Host "PASS: Three controller voters ($($VoterIds -join ','))" `
    -ForegroundColor Green

$Leader = [int]$LeaderMatch.Groups[1].Value
$FailedPod = kubectl --context kind-euroflow-ha -n euroflow get pods -l "broker-identity=kafka-$($Leader - 1)" -o "jsonpath={.items[0].metadata.name}"

if ($LASTEXITCODE -ne 0 -or -not $FailedPod) {
    throw "Controller broker pod resolution failed."
}

Wait-FullReplication

Send-Message $Baseline
Assert-Messages @($Baseline)

Write-Host "PASS: Baseline authenticated messaging" `
    -ForegroundColor Green

$Denied = Invoke-Kafka "kafka-verification" `
    "kafka-console-producer.sh" @(
        "--bootstrap-server", $Bootstrap,
        "--producer.config", "/run/kafka-client/client.properties",
        "--topic", "euroflow.order.created.v1",
        "--producer-property", "acks=all",
        "--producer-property", "max.block.ms=10000"
    ) "unauthorized-verification-message"

if (
    $Denied.Text -notmatch 'TopicAuthorizationException|TOPIC_AUTHORIZATION_FAILED|Not authorized'
) {
    throw "Unauthorized topic rejection not demonstrated."
}

Write-Host "PASS: Unauthorized topic production rejected" `
    -ForegroundColor Green

Write-Host "Testing controller failure: $FailedPod" `
    -ForegroundColor Cyan

kubectl --context $Context -n $Namespace `
    delete pod $FailedPod --wait=false

if ($LASTEXITCODE -ne 0) {
    throw "Broker failure injection failed."
}

$Deadline = (Get-Date).AddSeconds(120)
$NewLeader = $Leader

do {
    try {
        $Current = Get-Quorum

        $Match = [regex]::Match(
            $Current,
            '(?m)^LeaderId:\s+([123])\s*$'
        )

        if ($Match.Success) {
            $NewLeader = [int]$Match.Groups[1].Value

            if ($NewLeader -ne $Leader) {
                break
            }
        }
    }
    catch {
        Write-Host "Waiting for controller election..."
    }

    Start-Sleep -Seconds 3

} while ((Get-Date) -lt $Deadline)

if ($NewLeader -eq $Leader) {
    throw "Controller leadership transfer not demonstrated."
}

Write-Host "PASS: Controller failover $Leader -> $NewLeader" `
    -ForegroundColor Green

Send-Message $DuringFailure

Assert-Messages @(
    $Baseline,
    $DuringFailure
)

kubectl --context $Context -n $Namespace `
    rollout status deployment --timeout=300s

if ($LASTEXITCODE -ne 0) {
    throw "Kafka StatefulSet recovery failed."
}

Wait-FullReplication

Send-Message $AfterRecovery

Assert-Messages @(
    $Baseline,
    $DuringFailure,
    $AfterRecovery
)

$Plaintext = Invoke-Kafka "kafka-verification" `
    "kafka-broker-api-versions.sh" @(
        "--bootstrap-server",
        "kafka-0.kafka.euroflow.svc.cluster.local:29092"
    )

if (
    $Plaintext.Text -match 'Produce\(0\)' -or
    $Plaintext.Code -eq 0
) {
    throw "Unauthenticated connection rejection not demonstrated."
}

Write-Host "PASS: Unauthenticated connection rejected" `
    -ForegroundColor Green

Get-Quorum

kubectl --context $Context -n $Namespace get pods -o wide

kubectl --context $Context -n $Namespace get pvc

Write-Host "KUBERNETES KAFKA HA AND SECURITY VALIDATION PASSED" `
    -ForegroundColor Green