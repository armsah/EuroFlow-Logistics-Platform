param(
    [string]$Context = "kind-euroflow-ha-fresh",

    [string]$BackupRoot = (
        Join-Path $env:LOCALAPPDATA "EuroFlow\disaster-recovery"
    )
)

$ErrorActionPreference = "Stop"

if ($Context -ne "kind-euroflow-ha-fresh") {
    throw "Unsupported Kubernetes context."
}

$Namespace = "euroflow"
$Run = Get-Date -Format "yyyyMMdd-HHmmss"
$Directory = Join-Path $BackupRoot "kafka-k8s-$Run"

New-Item -ItemType Directory -Path $Directory |
    Out-Null

$Identity = [Security.Principal.WindowsIdentity]::GetCurrent().Name

icacls $Directory /inheritance:r /grant:r "${Identity}:(OI)(CI)F" |
    Out-Null

if ($LASTEXITCODE -ne 0) {
    throw "Backup directory protection failed."
}

function Assert-Native {
    param([string]$Operation)

    if ($LASTEXITCODE -ne 0) {
        throw "$Operation failed."
    }
}

$Volumes = @()
$Results = @()

foreach ($Ordinal in 0..2) {

    $Claim = "data-kafka-$Ordinal"

    $Raw = kubectl --context $Context -n $Namespace `
        get pvc $Claim -o json

    Assert-Native "PVC retrieval"

    $Pvc = ($Raw -join "`n") | ConvertFrom-Json

    if ($Pvc.status.phase -ne "Bound") {
        throw "Unbound PVC: $Claim"
    }

    $Raw = kubectl --context $Context `
        get pv $Pvc.spec.volumeName -o json

    Assert-Native "PV retrieval"

    $Pv = ($Raw -join "`n") | ConvertFrom-Json

    if ($Pv.spec.persistentVolumeReclaimPolicy -ne "Retain") {
        throw "PV retention policy is not Retain."
    }

    $StoragePath = $Pv.spec.hostPath.path

    if (-not $StoragePath) {
        $StoragePath = $Pv.spec.local.path
    }

    $Nodes = @(
        $Pv.spec.nodeAffinity.required.nodeSelectorTerms |
            ForEach-Object {
                $_.matchExpressions
            } |
            Where-Object {
                $_.key -eq "kubernetes.io/hostname"
            } |
            ForEach-Object {
                $_.values
            } |
            Sort-Object -Unique
    )

    if ($Nodes.Count -ne 1) {
        throw "Unexpected PV node affinity."
    }

    $Node = $Nodes[0]

    if ($Node -notmatch '^euroflow-ha-fresh-worker[0-9]*$') {
        throw "Unexpected storage node."
    }

    if (
        -not $StoragePath -or
        $StoragePath -notmatch '^/[a-zA-Z0-9_./-]+$' -or
        $StoragePath -match '(^|/)\.\.(/|$)'
    ) {
        throw "Unexpected storage path."
    }

    docker exec $Node test -d $StoragePath

    Assert-Native "Storage directory verification"

    $Volumes += [pscustomobject]@{
        Ordinal = $Ordinal
        Claim = $Claim
        Volume = $Pvc.spec.volumeName
        Node = $Node
        StoragePath = $StoragePath
    }

    Write-Host "PASS: Broker $Ordinal storage verified"
}

$Volumes | ConvertTo-Json -Depth 10 |
    Set-Content (Join-Path $Directory "storage-metadata.json") `
        -Encoding UTF8

$Timer = [Diagnostics.Stopwatch]::StartNew()
$RestartRequired = $false
$BackupSucceeded = $false

try {
    foreach ($Ordinal in 0..2) {

        kubectl --context $Context -n $Namespace `
            rollout status "deployment/euroflow-broker-$Ordinal" `
            --timeout=120s

        Assert-Native "Broker readiness"
    }

    $RestartRequired = $true

    foreach ($Ordinal in 0..2) {

        kubectl --context $Context -n $Namespace `
            scale "deployment/euroflow-broker-$Ordinal" `
            --replicas=0

        Assert-Native "Broker shutdown"
    }

    $Stopped = $false

    for ($Attempt = 1; $Attempt -le 90; $Attempt++) {

        $Pods = @(
            kubectl --context $Context -n $Namespace `
                get pods -l app=kafka -o name
        )

        Assert-Native "Broker shutdown inspection"

        if ($Pods.Count -eq 0) {
            $Stopped = $true
            break
        }

        Start-Sleep -Seconds 2
    }

    if (-not $Stopped) {
        throw "Kafka shutdown incomplete."
    }

    Write-Host "PASS: All brokers stopped"

    foreach ($Volume in $Volumes) {

        $File = Join-Path $Directory `
            "kafka-$($Volume.Ordinal).tar.gz"

        $Command = 'docker exec {0} tar -czf - -C "{1}" . > "{2}"' -f `
            $Volume.Node,$Volume.StoragePath,$File

        cmd.exe /d /c $Command

        Assert-Native "Binary Kafka backup"

        if (
            -not (Test-Path $File) -or
            (Get-Item $File).Length -eq 0
        ) {
            throw "Backup missing or empty."
        }

        $Archive = @(
            tar.exe -tzf $File
        )

        Assert-Native "Archive validation"

        if (-not ($Archive -match 'meta\.properties$')) {
            throw "Kafka metadata missing."
        }

        if (-not ($Archive -match '__cluster_metadata')) {
            throw "KRaft metadata missing."
        }

        $Results += [pscustomobject]@{
            Broker = $Volume.Ordinal
            File = (Get-Item $File).Name
            Bytes = (Get-Item $File).Length
            SHA256 = (
                Get-FileHash $File -Algorithm SHA256
            ).Hash
            ArchiveEntries = $Archive.Count
            Result = "PASS"
        }

        Write-Host "PASS: Broker $($Volume.Ordinal) archive"
    }

    $BackupSucceeded = $true
}
finally {
    if ($RestartRequired) {

        $RestartFailures = @()

        foreach ($Ordinal in 0..2) {

            kubectl --context $Context -n $Namespace `
                scale "deployment/euroflow-broker-$Ordinal" `
                --replicas=1

            if ($LASTEXITCODE -ne 0) {
                $RestartFailures += $Ordinal
            }
        }

        foreach ($Ordinal in 0..2) {

            kubectl --context $Context -n $Namespace `
                rollout status "deployment/euroflow-broker-$Ordinal" `
                --timeout=300s

            if ($LASTEXITCODE -ne 0) {
                $RestartFailures += $Ordinal
            }
        }

        if ($RestartFailures.Count -gt 0) {
            throw "Broker restart requires intervention."
        }
    }
}

if (-not $BackupSucceeded) {
    throw "Kafka backup incomplete."
}

$Bootstrap = "kafka-0.kafka.euroflow.svc.cluster.local:29092,kafka-1.kafka.euroflow.svc.cluster.local:29092,kafka-2.kafka.euroflow.svc.cluster.local:29092"

$QuorumReady = $false

for ($Attempt = 1; $Attempt -le 20; $Attempt++) {

    $Previous = $ErrorActionPreference

    try {
        $ErrorActionPreference = "Continue"

        $Quorum = kubectl --context $Context -n $Namespace `
            exec kafka-admin -- `
            /opt/kafka/bin/kafka-metadata-quorum.sh `
            --bootstrap-server $Bootstrap `
            --command-config /run/kafka-client/client.properties `
            describe --status 2>&1

        $Code = $LASTEXITCODE
    }
    finally {
        $ErrorActionPreference = $Previous
    }

    $Text = $Quorum -join "`n"

    if (
        $Code -eq 0 -and
        $Text -match '(?m)^LeaderId:\s+[123]\s*$' -and
        $Text -match '(?m)^MaxFollowerLag:\s+0\s*$'
    ) {
        $QuorumReady = $true
        break
    }

    Start-Sleep -Seconds 5
}

if (-not $QuorumReady) {
    throw "Kafka quorum recovery not verified."
}

$Quorum

$Timer.Stop()

$Report = [ordered]@{
    Timestamp = (Get-Date).ToUniversalTime().ToString("o")
    Context = $Context
    Result = "PASS"
    Archives = $Results
    QuorumRecovered = $true
    TotalSeconds = [math]::Round(
        $Timer.Elapsed.TotalSeconds, 2
    )
}

$Report | ConvertTo-Json -Depth 20 |
    Set-Content (Join-Path $Directory "verification.json") `
        -Encoding UTF8

$Report | ConvertTo-Json -Depth 20

Write-Host "Backup directory: $Directory"

Write-Host "AUTOMATED KAFKA BACKUP PASSED" `
    -ForegroundColor Green