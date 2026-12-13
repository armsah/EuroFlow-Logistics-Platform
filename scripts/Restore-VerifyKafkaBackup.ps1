param(
    [string]$BackupRoot = (
        Join-Path $env:LOCALAPPDATA "EuroFlow\disaster-recovery"
    ),

    [string]$BackupDirectory = ""
)

$ErrorActionPreference = "Stop"

if (-not $BackupDirectory) {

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

    $BackupDirectory = $Latest.FullName
}

$BackupDirectory = (Resolve-Path $BackupDirectory).Path

$Report = Get-Content `
    (Join-Path $BackupDirectory "verification.json") `
    -Raw | ConvertFrom-Json

if (
    $Report.Result -ne "PASS" -or
    @($Report.Archives).Count -ne 3
) {
    throw "Incomplete Kafka backup."
}

$Results = @()
$Timer = [Diagnostics.Stopwatch]::StartNew()

foreach ($Archive in $Report.Archives) {

    if ($Archive.File -notmatch '^kafka-[012]\.tar\.gz$') {
        throw "Unexpected archive filename."
    }

    $File = Join-Path $BackupDirectory $Archive.File

    if (
        (Get-FileHash $File -Algorithm SHA256).Hash `
            -ne $Archive.SHA256
    ) {
        throw "Archive checksum mismatch."
    }

    $Volume = "euroflow-kafka-restore-" +
        [guid]::NewGuid().ToString("N")

    docker volume create $Volume | Out-Null

    if ($LASTEXITCODE -ne 0) {
        throw "Temporary volume creation failed."
    }

    $Temporary = Join-Path $env:TEMP `
        ("kafka-restore-" + [guid]::NewGuid().ToString("N") + ".sh")

    try {
        $Test = @"
set -eu
set -o pipefail

mkdir -p /tmp/reference

tar -xzf /backup/$($Archive.File) -C /tmp/reference
tar -xzf /backup/$($Archive.File) -C /restore

(cd /tmp/reference && find . -type f -exec sha256sum {} + | sort) > /tmp/reference.sha256

(cd /restore && find . -type f -exec sha256sum {} + | sort) > /tmp/restored.sha256

cmp /tmp/reference.sha256 /tmp/restored.sha256

count=`$(wc -l < /tmp/restored.sha256)

test "`$count" -gt 0

echo "VERIFIED_FILES=`$count"
"@

        [IO.File]::WriteAllText(
            $Temporary,
            $Test.Replace("`r","") + "`n",
            (New-Object System.Text.UTF8Encoding($false))
        )

        $Output = docker run --rm `
            --network none `
            --memory 256m `
            --cpus 0.5 `
            --mount "type=bind,source=$Temporary,target=/verify.sh,readonly" `
            --mount "type=bind,source=$BackupDirectory,target=/backup,readonly" `
            --mount "type=volume,source=$Volume,target=/restore" `
            postgres:17-alpine `
            sh /verify.sh

        if ($LASTEXITCODE -ne 0) {
            throw "Kafka restoration integrity failed."
        }

        $Text = $Output -join "`n"

        if ($Text -notmatch 'VERIFIED_FILES=\s*(\d+)') {
            throw "Restored file count unavailable."
        }

        $Count = [int]$Matches[1]

        $Results += [pscustomobject]@{
            Broker = $Archive.Broker
            FilesVerified = $Count
            Result = "PASS"
        }

        Write-Host "PASS: Broker $($Archive.Broker), $Count restored files" `
            -ForegroundColor Green
    }
    finally {
        Remove-Item $Temporary -Force `
            -ErrorAction SilentlyContinue

        docker volume rm $Volume | Out-Null

        if ($LASTEXITCODE -ne 0) {
            throw "Temporary volume cleanup failed."
        }
    }
}

$Timer.Stop()

$Evidence = [ordered]@{
    Timestamp = (Get-Date).ToUniversalTime().ToString("o")
    Result = "PASS"
    Brokers = $Results
    TotalFiles = (
        $Results | Measure-Object FilesVerified -Sum
    ).Sum
    Seconds = [math]::Round(
        $Timer.Elapsed.TotalSeconds, 2
    )
}

$Evidence | ConvertTo-Json -Depth 10 |
    Set-Content `
        (Join-Path $BackupDirectory "restore-verification.json") `
        -Encoding UTF8

$Evidence | ConvertTo-Json -Depth 10

Write-Host "KAFKA RESTORATION AUTOMATION PASSED" `
    -ForegroundColor Green