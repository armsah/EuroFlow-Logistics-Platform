
$env:EUROFLOW_KAFKA_SECRETS = (
    Join-Path $env:LOCALAPPDATA "EuroFlow\kafka-ha-secrets"
).Replace('\', '/')
$ErrorActionPreference = "Stop"

$Root = Split-Path $PSScriptRoot -Parent
$Compose = Join-Path $Root "docker-compose.kafka-ha.yml"
$Topic = "euroflow.ha.verification"

function Invoke-KafkaCompose {
    param([string[]]$Arguments)

    docker compose -f $Compose @Arguments

    if ($LASTEXITCODE -ne 0) {
        throw "Kafka Compose operation failed: $Arguments"
    }
}

function Send-VerificationMessage {
    param(
        [string]$Broker,
        [string]$Message
    )

    $Message | docker compose -f $Compose exec -T $Broker `
        /opt/kafka/bin/kafka-console-producer.sh --producer.config /run/kafka-security/kafka-verification.properties `
        --bootstrap-server "${Broker}:29092" `
        --topic $Topic `
        --producer-property acks=all `
        --producer-property enable.idempotence=true `
        --producer-property delivery.timeout.ms=30000 `
        --producer-property request.timeout.ms=10000

    if ($LASTEXITCODE -ne 0) {
        throw "Message production failed."
    }
}

function Assert-Messages {
    param(
        [string]$Broker,
        [string[]]$Expected
    )

    $Group = "ha-test-" + [guid]::NewGuid().ToString("N")

    $Messages = docker compose -f $Compose exec -T $Broker `
        /opt/kafka/bin/kafka-console-consumer.sh --consumer.config /run/kafka-security/kafka-verification.properties `
        --bootstrap-server "${Broker}:29092" `
        --topic $Topic `
        --group $Group `
        --from-beginning `
        --timeout-ms 15000

    foreach ($Message in $Expected) {
        if ($Messages -notcontains $Message) {
            throw "Expected message not recovered: $Message"
        }
    }

    Write-Host "MESSAGE PERSISTENCE VERIFIED" `
        -ForegroundColor Green
}

function Wait-FullReplication {
    $Deadline = (Get-Date).AddSeconds(180)

    do {
        $Description = Invoke-KafkaCompose @(
            "exec", "-T", "kafka-1",
            "/opt/kafka/bin/kafka-topics.sh", "--command-config", "/run/kafka-security/kafka-admin.properties",
            "--bootstrap-server", "kafka-1:29092",
            "--describe", "--topic", $Topic
        )

        $Partitions = @(
            $Description | Where-Object {
                $_ -match "Partition:\s+\d+"
            }
        )

        $Synchronized = @(
            $Partitions | Where-Object {
                $_ -match "Isr:\s+\d+,\d+,\d+(?:\s|$)"
            }
        )

        if ($Partitions.Count -eq 3 -and
            $Synchronized.Count -eq 3) {

            $Description

            Write-Host "FULL REPLICATION RESTORED" `
                -ForegroundColor Green
            return
        }

        Start-Sleep -Seconds 5

    } while ((Get-Date) -lt $Deadline)

    throw "Replica synchronization timed out."
}

$RunId = [guid]::NewGuid().ToString("N")
$Before = "BEFORE-FAILURE-$RunId"
$During = "DURING-FAILURE-$RunId"
$After = "AFTER-RECOVERY-$RunId"

try {
    Invoke-KafkaCompose @(
        "up", "-d", "--wait", "--wait-timeout", "240"
    )

    Wait-FullReplication

    Send-VerificationMessage "kafka-1" $Before
    Assert-Messages "kafka-1" @($Before)

    Write-Host "PASS: Baseline messaging" `
        -ForegroundColor Green

    $Quorum = Invoke-KafkaCompose @(
        "exec", "-T", "kafka-1",
        "/opt/kafka/bin/kafka-metadata-quorum.sh", "--command-config", "/run/kafka-security/kafka-admin.properties",
        "--bootstrap-server", "kafka-1:29092",
        "describe", "--status"
    )

    $LeaderLine = $Quorum |
        Where-Object { $_ -match "^LeaderId:\s+[123]\s*$" } |
        Select-Object -First 1

    if (-not $LeaderLine) {
        throw "Could not identify controller leader."
    }

    $LeaderId = [regex]::Match(
        $LeaderLine, "\d+"
    ).Value

    $FailedBroker = "kafka-$LeaderId"

    $Survivor = @(
        "kafka-1", "kafka-2", "kafka-3"
    ) | Where-Object {
        $_ -ne $FailedBroker
    } | Select-Object -First 1

    Write-Host "Stopping controller leader: $FailedBroker" `
        -ForegroundColor Cyan

    Invoke-KafkaCompose @("stop", $FailedBroker)

    Start-Sleep -Seconds 10

    Send-VerificationMessage $Survivor $During
    Assert-Messages $Survivor @($Before, $During)

    Write-Host "PASS: Messaging during broker failure" `
        -ForegroundColor Green

    $NewQuorum = Invoke-KafkaCompose @(
        "exec", "-T", $Survivor,
        "/opt/kafka/bin/kafka-metadata-quorum.sh", "--command-config", "/run/kafka-security/kafka-admin.properties",
        "--bootstrap-server", "${Survivor}:29092",
        "describe", "--status"
    )

    $NewQuorum

    $NewLeader = $NewQuorum |
        Where-Object { $_ -match "^LeaderId:\s+[123]\s*$" } |
        Select-Object -First 1

    if (-not $NewLeader -or
        $NewLeader -match "^LeaderId:\s+$LeaderId\s*$") {
        throw "Controller failover verification failed."
    }

    Write-Host "PASS: Controller leader failover" `
        -ForegroundColor Green

    Invoke-KafkaCompose @("start", $FailedBroker)

    Wait-FullReplication

    Send-VerificationMessage "kafka-1" $After

    Assert-Messages "kafka-1" @(
        $Before, $During, $After
    )

    Write-Host "PASS: Broker recovery and synchronization" `
        -ForegroundColor Green

    Invoke-KafkaCompose @("restart")

    Invoke-KafkaCompose @(
        "up", "-d", "--wait", "--wait-timeout", "240"
    )

    Wait-FullReplication

    Assert-Messages "kafka-1" @(
        $Before, $During, $After
    )

    Write-Host "PASS: Persistence across cluster restart" `
        -ForegroundColor Green

    Write-Host "EUROFLOW KAFKA HA VALIDATION PASSED" `
        -ForegroundColor Green

} finally {
    Invoke-KafkaCompose @(
        "up", "-d", "--wait", "--wait-timeout", "240"
    )
}