param(
    [string]$Context = "kind-euroflow-ha-fresh",

    [string]$BackupRoot = (
        Join-Path $env:LOCALAPPDATA "EuroFlow\disaster-recovery"
    )
)

$RecoveryPasswordBytes = New-Object byte[] 48
$RecoveryPasswordGenerator = [Security.Cryptography.RandomNumberGenerator]::Create()

try {
    $RecoveryPasswordGenerator.GetBytes($RecoveryPasswordBytes)
    $RecoveryPassword = [Convert]::ToBase64String($RecoveryPasswordBytes)
}
finally {
    $RecoveryPasswordGenerator.Dispose()
    [Array]::Clear($RecoveryPasswordBytes,0,$RecoveryPasswordBytes.Length)
}



$ErrorActionPreference = "Stop"

if ($Context -ne "kind-euroflow-ha-fresh") {
    throw "Only the isolated verification cluster is supported."
}

$Namespace = "euroflow"
$Run = Get-Date -Format "yyyyMMdd-HHmmss"

$Directory = Join-Path $BackupRoot "postgres-k8s-$Run"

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

$Pod = (
    kubectl --context $Context -n $Namespace `
        get pods -l app=postgres `
        -o 'jsonpath={.items[0].metadata.name}'
).Trim()

Assert-Native "PostgreSQL pod lookup"

$Databases = @(
    "euroflow_orders",
    "euroflow_inventory",
    "euroflow_shipments"
)

$RestoreContainer = "euroflow-pg-restore-$Run"
$RestorePassword = [guid]::NewGuid().ToString("N") +
    [guid]::NewGuid().ToString("N")

$Results = @()

$Timer = [Diagnostics.Stopwatch]::StartNew()

$CountSql = @"
SELECT format(
    'SELECT %L || chr(124) || count(*) FROM %I.%I;',
    schemaname || '.' || tablename,
    schemaname,
    tablename
)
FROM pg_tables
WHERE schemaname = 'public'
ORDER BY tablename;
\gexec
"@

try {
    docker run -d `
        --name $RestoreContainer `
        --network none `
        --memory 768m `
        --cpus 1 `
        -e "POSTGRES_PASSWORD=$($RecoveryPassword)" `
        postgres:17-alpine | Out-Null

    Assert-Native "Isolated restoration container"

    $Ready = $false

    for ($Attempt = 1; $Attempt -le 60; $Attempt++) {

        docker exec $RestoreContainer `
            pg_isready -U postgres | Out-Null

        if ($LASTEXITCODE -eq 0) {
            $Ready = $true
            break
        }

        Start-Sleep -Seconds 2
    }

    if (-not $Ready) {
        throw "Restoration database unavailable."
    }

    foreach ($Database in $Databases) {

        $RemoteFile = "/tmp/$Database-$Run.dump"
        $LocalFile = Join-Path $Directory "$Database.dump"

        $DatabaseTimer = [Diagnostics.Stopwatch]::StartNew()

        $DumpCommand = 'PGPASSWORD="$POSTGRES_PASSWORD" pg_dump -U "$POSTGRES_USER" -Fc -f ' +
            $RemoteFile + ' ' + $Database

        try {
            kubectl --context $Context -n $Namespace `
                exec $Pod -c postgres -- sh -ec $DumpCommand

            Assert-Native "Backup: $Database"

            Push-Location $Directory

            try {
                $RelativeFile = "./$Database.dump"

                $PreviousPreference = $ErrorActionPreference

                try {
                    $ErrorActionPreference = "Continue"

                    $TransferOutput = kubectl --context $Context `
                        -n $Namespace cp `
                        "${Pod}:$RemoteFile" `
                        $RelativeFile -c postgres 2>&1

                    $TransferCode = $LASTEXITCODE
                }
                finally {
                    $ErrorActionPreference = $PreviousPreference
                }

                if ($TransferCode -ne 0) {
                    $TransferOutput
                    throw "Backup transfer failed: $Database"
                }

                if (
                    -not (Test-Path $RelativeFile) -or
                    (Get-Item $RelativeFile).Length -eq 0
                ) {
                    throw "Backup file missing or empty."
                }

                Write-Host "PASS: Binary backup transferred"
            }
            finally {
                Pop-Location
            }

            Assert-Native "Backup transfer: $Database"
        }
        finally {
            kubectl --context $Context -n $Namespace `
                exec $Pod -c postgres -- rm -f $RemoteFile |
                Out-Null
        }

        $Hash = (
            Get-FileHash $LocalFile -Algorithm SHA256
        ).Hash

        $SourceCommand = 'PGPASSWORD="$POSTGRES_PASSWORD" psql -X -w -q -A -t -U "$POSTGRES_USER" -v ON_ERROR_STOP=1 -d ' +
            $Database

        $SourceCounts = @(
            $CountSql |
                kubectl --context $Context -n $Namespace `
                    exec -i $Pod -c postgres -- sh -ec $SourceCommand
        )

        Assert-Native "Source row counts: $Database"

        docker exec $RestoreContainer `
            createdb -U postgres $Database

        Assert-Native "Restoration database creation"

        docker cp $LocalFile `
            "${RestoreContainer}:/tmp/restore.dump"

        Assert-Native "Restoration archive transfer"

        docker exec $RestoreContainer `
            pg_restore `
                -U postgres `
                -d $Database `
                --exit-on-error `
                --no-owner `
                --no-privileges `
                /tmp/restore.dump

        Assert-Native "Database restoration: $Database"

        $RestoredCounts = @(
            $CountSql |
                docker exec -i $RestoreContainer `
                    psql -X -w -q -A -t `
                    -U postgres `
                    -v ON_ERROR_STOP=1 `
                    -d $Database
        )

        Assert-Native "Restored row counts: $Database"

        $SourceCounts = @(
            $SourceCounts |
                Where-Object { $_ -match '^public\..+\|\d+$' } |
                Sort-Object
        )

        $RestoredCounts = @(
            $RestoredCounts |
                Where-Object { $_ -match '^public\..+\|\d+$' } |
                Sort-Object
        )

        if ($SourceCounts.Count -eq 0) {
            throw "No source table counts returned."
        }

        if (@(
            Compare-Object $SourceCounts $RestoredCounts
        ).Count -ne 0) {
            throw "Restored row counts differ: $Database"
        }

        if (
            (Get-FileHash $LocalFile -Algorithm SHA256).Hash `
                -ne $Hash
        ) {
            throw "Backup checksum changed."
        }

        $DatabaseTimer.Stop()

        $Results += [pscustomobject]@{
            Database = $Database
            File = "$Database.dump"
            SHA256 = $Hash
            Bytes = (Get-Item $LocalFile).Length
            Tables = $SourceCounts.Count
            RowCounts = $SourceCounts
            Restoration = "PASS"
            Seconds = [math]::Round(
                $DatabaseTimer.Elapsed.TotalSeconds, 2
            )
        }

        Write-Host "PASS: $Database backup, restore and row counts" `
            -ForegroundColor Green
    }

    $Timer.Stop()

    $Report = [ordered]@{
        Timestamp = (Get-Date).ToUniversalTime().ToString("o")
        Context = $Context
        Result = "PASS"
        Databases = $Results
        TotalSeconds = [math]::Round(
            $Timer.Elapsed.TotalSeconds, 2
        )
    }

    $Report | ConvertTo-Json -Depth 20 |
        Set-Content `
            (Join-Path $Directory "verification.json") `
            -Encoding UTF8

    $Report | ConvertTo-Json -Depth 20

    Write-Host "Backup directory: $Directory"

    Write-Host "AUTOMATED POSTGRESQL RECOVERY PASSED" `
        -ForegroundColor Green
}
finally {
    docker rm -f -v $RestoreContainer |
        Out-Null

    Remove-Variable RestorePassword `
        -ErrorAction SilentlyContinue
}