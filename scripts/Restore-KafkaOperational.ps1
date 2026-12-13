param(
    [string]$BackupRoot = (
        Join-Path $env:LOCALAPPDATA "EuroFlow\disaster-recovery"
    ),

    [string]$CredentialRoot = (
        Join-Path $env:LOCALAPPDATA `
            "EuroFlow\kubernetes-kafka-ha-fresh-secrets"
    )
,
    [scriptblock]$CoordinatedRecoveryAction
)

$ErrorActionPreference = "Stop"

function Assert-Native {
    param([string]$Operation)

    if ($LASTEXITCODE -ne 0) {
        throw "$Operation failed."
    }
}

$Latest = Get-ChildItem $BackupRoot -Directory `
    -Filter "kafka-k8s-*" |
    Where-Object {
        Test-Path (Join-Path $_.FullName "verification.json")
    } |
    Sort-Object Name -Descending |
    Select-Object -First 1

if (-not $Latest) {
    throw "Verified Kafka backup unavailable."
}

$Report = Get-Content `
    (Join-Path $Latest.FullName "verification.json") `
    -Raw | ConvertFrom-Json

if (
    $Report.Result -ne "PASS" -or
    @($Report.Archives).Count -ne 3
) {
    throw "Incomplete backup evidence."
}

foreach ($Ordinal in 0..2) {

    $Entry = @(
        $Report.Archives |
            Where-Object {
                $_.Broker -eq $Ordinal -and
                $_.File -eq "kafka-$Ordinal.tar.gz"
            }
    )

    if ($Entry.Count -ne 1) {
        throw "Missing or duplicate broker archive."
    }

    $Archive = Join-Path $Latest.FullName $Entry[0].File

    if (
        (Get-FileHash $Archive -Algorithm SHA256).Hash `
            -ne $Entry[0].SHA256
    ) {
        throw "Backup checksum mismatch."
    }
}

$Startup = (
    Resolve-Path "infra/kafka/start-kubernetes-broker.sh"
).Path

$AdminDirectory = Join-Path $CredentialRoot `
    "clients\kafka-admin"

$VerifierDirectory = Join-Path $CredentialRoot `
    "clients\kafka-verification"

foreach ($Directory in @(
    $AdminDirectory,
    $VerifierDirectory
)) {
    foreach ($File in @(
        "client.properties",
        "truststore.p12"
    )) {
        if (-not (Test-Path (Join-Path $Directory $File))) {
            throw "Required recovery credential unavailable."
        }
    }
}

$Run = "ef-dr-" + [guid]::NewGuid().ToString("N").Substring(0,12)

$Network = "$Run-network"

$Temporary = Join-Path $env:LOCALAPPDATA `
    "EuroFlow\$Run"

New-Item -ItemType Directory -Path $Temporary |
    Out-Null

$Identity = [Security.Principal.WindowsIdentity]::GetCurrent().Name

icacls $Temporary /inheritance:r `
    /grant:r "${Identity}:(OI)(CI)F" | Out-Null

Assert-Native "Recovery directory protection"

$Containers = @()
$Volumes = @()
$NetworkCreated = $false

$Bootstrap = (
    0..2 | ForEach-Object {
        "kafka-$_.kafka.euroflow.svc.cluster.local:29092"
    }
) -join ","

function Invoke-Kafka {
    param(
        [string]$Credentials,
        [string]$Tool,
        [string[]]$Arguments
    )

    $Previous = $ErrorActionPreference

    try {
        $ErrorActionPreference = "Continue"

        $Output = docker run --rm `
            --network $Network `
            --user "1000:1000" `
            --memory 384m `
            --cpus 0.5 `
            -e "KAFKA_HEAP_OPTS=-Xms64m -Xmx192m" `
            --mount "type=bind,source=$Credentials,target=/run/kafka-client,readonly" `
            apache/kafka:4.1.1 `
            "/opt/kafka/bin/$Tool" `
            @Arguments 2>&1

        $Code = $LASTEXITCODE
    }
    finally {
        $ErrorActionPreference = $Previous
    }

    return [pscustomobject]@{
        ExitCode = $Code
        Text = ($Output -join "`n")
    }
}

$Timer = [Diagnostics.Stopwatch]::StartNew()

try {
    docker network create --internal $Network |
        Out-Null

    Assert-Native "Isolated recovery network"

    $NetworkCreated = $true

    $ClusterId = $null

    foreach ($Ordinal in 0..2) {

        $Volume = "$Run-data-$Ordinal"

        docker volume create $Volume | Out-Null

        Assert-Native "Recovery volume creation"

        $Volumes += $Volume

        $ArchiveName = "kafka-$Ordinal.tar.gz"

        $RestoreCommand = "tar -xzf /backup/$ArchiveName -C /restore && chown -R 1000:1000 /restore"

        docker run --rm `
            --network none `
            --mount "type=bind,source=$($Latest.FullName),target=/backup,readonly" `
            --mount "type=volume,source=$Volume,target=/restore" `
            postgres:17-alpine `
            sh -ec $RestoreCommand

        Assert-Native "Broker $Ordinal archive restoration"

        $Metadata = docker run --rm `
            --network none `
            --mount "type=volume,source=$Volume,target=/restore,readonly" `
            postgres:17-alpine `
            cat /restore/logs/meta.properties

        Assert-Native "Restored Kafka metadata"

        $MetadataText = $Metadata -join "`n"

        if ($MetadataText -notmatch '(?m)^cluster\.id=([A-Za-z0-9_-]{22})\s*$') {
            throw "Restored cluster ID unavailable."
        }

        $RestoredClusterId = $Matches[1]

        if (-not $ClusterId) {
            $ClusterId = $RestoredClusterId
        }

        if ($ClusterId -ne $RestoredClusterId) {
            throw "Inconsistent Kafka cluster identity."
        }

        if ($MetadataText -notmatch "(?m)^node\.id=$($Ordinal + 1)\s*$") {
            throw "Unexpected restored broker identity."
        }

        $BrokerDirectory = Join-Path $Temporary `
            "broker-$Ordinal"

        $SecurityDirectory = Join-Path $BrokerDirectory `
            "$Ordinal"

        New-Item -ItemType Directory `
            -Path $SecurityDirectory -Force |
            Out-Null

        $Source = Join-Path $CredentialRoot "broker"

        Copy-Item `
            (Join-Path $Source "kafka-$Ordinal.p12") `
            (Join-Path $SecurityDirectory "broker.p12")

        foreach ($File in @(
            "truststore.p12",
            "store-password",
            "broker-jaas"
        )) {
            Copy-Item `
                (Join-Path $Source $File) `
                (Join-Path $SecurityDirectory $File)
        }

        $Container = "$Run-broker-$Ordinal"

        $Dns = "kafka-$Ordinal.kafka.euroflow.svc.cluster.local"

        docker run -d `
            --name $Container `
            --network $Network `
            --network-alias $Dns `
            --hostname "kafka-$Ordinal" `
            --user "1000:1000" `
            --cap-drop ALL `
            --security-opt no-new-privileges `
            --memory 1536m `
            --cpus 1 `
            -e "CLUSTER_ID=$ClusterId" `
            -e "EUROFLOW_BROKER_ORDINAL=$Ordinal" `
            -e "EUROFLOW_REQUIRE_EXISTING_STORAGE=true" `
            -e "KAFKA_HEAP_OPTS=-Xms256m -Xmx512m" `
            --mount "type=volume,source=$Volume,target=/var/lib/kafka/data" `
            --mount "type=bind,source=$BrokerDirectory,target=/run/kafka-security,readonly" `
            --mount "type=bind,source=$Startup,target=/run/startup.sh,readonly" `
            --entrypoint /bin/bash `
            apache/kafka:4.1.1 `
            /run/startup.sh | Out-Null

        Assert-Native "Restored broker startup"

        $Containers += $Container

        Write-Host "PASS: Restored broker $Ordinal started"
    }

    $QuorumReady = $false

    for ($Attempt = 1; $Attempt -le 30; $Attempt++) {

        $Quorum = Invoke-Kafka `
            -Credentials $AdminDirectory `
            -Tool "kafka-metadata-quorum.sh" `
            -Arguments @(
                "--bootstrap-server", $Bootstrap,
                "--command-config", "/run/kafka-client/client.properties",
                "describe", "--status"
            )

        if (
            $Quorum.ExitCode -eq 0 -and
            $Quorum.Text -match '(?m)^LeaderId:\s+[123]\s*$' -and
            $Quorum.Text -match '(?m)^MaxFollowerLag:\s+0\s*$'
        ) {
            if ($Quorum.Text -match '(?m)^CurrentVoters:\s+(.+)$') {

                $Voters = $Matches[1] | ConvertFrom-Json

                if (@($Voters).Count -eq 3) {
                    $QuorumReady = $true
                    break
                }
            }
        }

        Start-Sleep -Seconds 5
    }

    if (-not $QuorumReady) {
        throw "Restored quorum did not become healthy."
    }

    $Quorum.Text

    Write-Host "PASS: Authenticated three-voter quorum restored"

    $Topics = Invoke-Kafka `
        -Credentials $AdminDirectory `
        -Tool "kafka-topics.sh" `
        -Arguments @(
            "--bootstrap-server", $Bootstrap,
            "--command-config", "/run/kafka-client/client.properties",
            "--describe"
        )

    if ($Topics.ExitCode -ne 0) {
        throw "Restored topic inspection failed."
    }

    $Policy = Get-Content "infra/kafka/acl-policy.json" `
        -Raw | ConvertFrom-Json

    $ApplicationTopics = @(
        [regex]::Matches(
            ($Policy | ConvertTo-Json -Depth 20),
            'euroflow\.[a-z-]+\.[a-z-]+\.v1'
        ) |
        ForEach-Object { $_.Value } |
        Sort-Object -Unique
    )

    if ($ApplicationTopics.Count -ne 8) {
        throw "Unexpected application topic policy."
    }

    $ExpectedTopics = @(
        foreach ($Topic in $ApplicationTopics) {
            $Topic
            "$Topic.DLT"
        }
    )

    foreach ($Topic in $ExpectedTopics) {

        $Pattern = '(?m)^\s*Topic:\s+' +
            [regex]::Escape($Topic) +
            '\s+.*ReplicationFactor:\s*3(?:\s|$)'

        if ($Topics.Text -notmatch $Pattern) {
            throw "Restored topic missing or under-replicated: $Topic"
        }
    }

    Write-Host "PASS: All 16 application topics restored"

    $Historical = Invoke-Kafka `
        -Credentials $VerifierDirectory `
        -Tool "kafka-console-consumer.sh" `
        -Arguments @(
            "--bootstrap-server", $Bootstrap,
            "--consumer.config", "/run/kafka-client/client.properties",
            "--topic", "euroflow.ha.verification",
            "--group", "ha-test-$Run",
            "--from-beginning",
            "--max-messages", "1",
            "--timeout-ms", "20000"
        )

    if (
        $Historical.ExitCode -ne 0 -or
        $Historical.Text -notmatch 'Processed a total of 1 messages'
    ) {
        throw "Historical message recovery failed."
    }

    Write-Host "PASS: Historical message recovered over TLS/SCRAM"

    $Timer.Stop()

    $Evidence = [ordered]@{
        Timestamp = (Get-Date).ToUniversalTime().ToString("o")
        Result = "PASS"
        ClusterId = $ClusterId
        Brokers = 3
        ControllerVoters = 3
        MaxFollowerLag = 0
        ApplicationTopics = 16
        HistoricalMessagesRecovered = 1
        Authentication = "TLS/SCRAM-SHA-512"
        RecoverySeconds = [math]::Round(
            $Timer.Elapsed.TotalSeconds, 2
        )
    }

    $Evidence | ConvertTo-Json -Depth 10 |
        Set-Content `
            (Join-Path $Latest.FullName "operational-recovery.json") `
            -Encoding UTF8

    $Evidence | ConvertTo-Json -Depth 10

    Write-Host "OPERATIONAL KAFKA RECOVERY PASSED" `
        -ForegroundColor Green

    if ($null -ne $CoordinatedRecoveryAction) {
        Write-Host "STARTING COORDINATED RECOVERY"

        & $CoordinatedRecoveryAction $Network $CredentialRoot

        Write-Host "COORDINATED RECOVERY CALLBACK COMPLETED"
    }
}
finally {
    foreach ($Container in $Containers) {
        docker rm -f $Container | Out-Null
    }

    foreach ($Volume in $Volumes) {
        docker volume rm $Volume | Out-Null
    }

    if ($NetworkCreated) {
        docker network rm $Network | Out-Null
    }

    Remove-Item $Temporary -Recurse -Force `
        -ErrorAction SilentlyContinue
}