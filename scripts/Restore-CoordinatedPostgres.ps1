param(
    [Parameter(Mandatory)]
    [string]$Network,

    [Parameter(Mandatory)]
    [string]$ConfigurationFile
)

$ErrorActionPreference = "Stop"

$Config = Get-Content $ConfigurationFile -Raw |
    ConvertFrom-Json

$NetworkInfo = docker network inspect $Network

if ($LASTEXITCODE -ne 0) {
    throw "Recovery network unavailable."
}

$NetworkInfo = ($NetworkInfo -join "`n") |
    ConvertFrom-Json

if (
    $Network -notmatch '^ef-dr-' -or
    $NetworkInfo[0].Internal -ne $true
) {
    throw "Refusing to use a non-isolated recovery network."
}

$Container = "$Network-postgres"
$Volume = "$Network-postgres-data"

$Admin = Get-Content (
    Join-Path $Config.DatabaseCredentials "admin.json"
) -Raw | ConvertFrom-Json

$Temporary = Join-Path $env:LOCALAPPDATA `
    "EuroFlow\$Network-postgres"

$CreatedContainer = $false
$CreatedVolume = $false

function Invoke-DockerChecked {
    param([string[]]$Arguments)

    $Output = & docker @Arguments

    if ($LASTEXITCODE -ne 0) {
        throw "Docker recovery operation failed."
    }

    return $Output
}

function Invoke-RecoverySql {
    param(
        [string]$Database,
        [string]$Sql
    )

    $Output = $Sql | docker exec -i $Container `
        psql -X -v ON_ERROR_STOP=1 `
        -U $Admin.username `
        -d $Database -At

    if ($LASTEXITCODE -ne 0) {
        throw "Recovery SQL operation failed."
    }

    return $Output
}

try {
    New-Item -ItemType Directory `
        -Path $Temporary -Force | Out-Null

    $User = [Security.Principal.WindowsIdentity]::GetCurrent().Name

    icacls $Temporary /inheritance:r `
        /grant:r "${User}:(OI)(CI)F" | Out-Null

    if ($LASTEXITCODE -ne 0) {
        throw "Temporary directory protection failed."
    }

    $PasswordFile = Join-Path $Temporary "admin-password"

    [IO.File]::WriteAllText(
        $PasswordFile,
        $Admin.password,
        (New-Object System.Text.UTF8Encoding($false))
    )

    $TlsDirectory = Join-Path $Temporary "tls"

    New-Item -ItemType Directory `
        -Path $TlsDirectory | Out-Null

    foreach ($File in @(
        "server.crt",
        "server.key",
        "ca.crt"
    )) {
        Copy-Item (
            Join-Path $Config.DatabaseTLS $File
        ) $TlsDirectory
    }

    $Hba = @"
local all all trust
hostnossl all all all reject
hostssl all all all scram-sha-256
"@

    [IO.File]::WriteAllText(
        (Join-Path $TlsDirectory "pg_hba.conf"),
        $Hba,
        (New-Object System.Text.UTF8Encoding($false))
    )

    Invoke-DockerChecked @(
        "volume","create",$Volume
    ) | Out-Null

    $CreatedVolume = $true

    Invoke-DockerChecked @(
        "run","-d",
        "--name",$Container,
        "--network",$Network,
        "--network-alias","postgres",
        "--memory","768m",
        "--cpus","1",
        "-e","POSTGRES_USER=$($Admin.username)",
        "-e","POSTGRES_PASSWORD_FILE=/run/admin-password",
        "-e","POSTGRES_INITDB_ARGS=--auth-host=scram-sha-256",
        "-v","${Volume}:/var/lib/postgresql/data",
        "-v","${PasswordFile}:/run/admin-password:ro",
        "-v","${TlsDirectory}:/run/recovery-tls:ro",
        "postgres:17-alpine"
    ) | Out-Null

    $CreatedContainer = $true

    $Ready = $false

    for ($i = 0; $i -lt 40; $i++) {
        docker exec $Container pg_isready -h 127.0.0.1 `
            -U $Admin.username -d postgres |
            Out-Null

        if ($LASTEXITCODE -eq 0) {
            $Ready = $true
            break
        }

        Start-Sleep -Seconds 2
    }

    if (-not $Ready) {
        throw "Recovered PostgreSQL startup failed."
    }

    Invoke-DockerChecked @(
        "exec","-u","0",$Container,
        "sh","-ec",
        "mkdir -p /var/lib/postgresql/recovery-tls; cp /run/recovery-tls/* /var/lib/postgresql/recovery-tls/; chown -R postgres:postgres /var/lib/postgresql/recovery-tls; chmod 600 /var/lib/postgresql/recovery-tls/server.key"
    ) | Out-Null

    Invoke-RecoverySql "postgres" @"
ALTER SYSTEM SET ssl = 'on';
ALTER SYSTEM SET ssl_min_protocol_version = 'TLSv1.2';
ALTER SYSTEM SET ssl_cert_file = '/var/lib/postgresql/recovery-tls/server.crt';
ALTER SYSTEM SET ssl_key_file = '/var/lib/postgresql/recovery-tls/server.key';
ALTER SYSTEM SET hba_file = '/var/lib/postgresql/recovery-tls/pg_hba.conf';
"@ | Out-Null

    Invoke-DockerChecked @(
        "restart",$Container
    ) | Out-Null

    $Ready = $false

    for ($i = 0; $i -lt 40; $i++) {
        docker exec $Container pg_isready -h 127.0.0.1 `
            -U $Admin.username -d postgres |
            Out-Null

        if ($LASTEXITCODE -eq 0) {
            $Ready = $true
            break
        }

        Start-Sleep -Seconds 2
    }

    if (-not $Ready) {
        throw "TLS-enabled PostgreSQL startup failed."
    }

    $SSL = Invoke-RecoverySql "postgres" "SHOW ssl;"

    if ($SSL -ne "on") {
        throw "PostgreSQL TLS not enabled."
    }

    $Report = Get-Content (
        Join-Path $Config.DatabaseBackup "verification.json"
    ) -Raw | ConvertFrom-Json

    $Results = @()

    foreach ($Service in @("order","inventory","shipment")) {

        $Migration = Get-Content (
            Join-Path $Config.DatabaseCredentials `
                "$Service-migration.json"
        ) -Raw | ConvertFrom-Json

        $Runtime = Get-Content (
            Join-Path $Config.DatabaseCredentials `
                "$Service-runtime.json"
        ) -Raw | ConvertFrom-Json

        $Database = $Runtime.database
        $Migrator = $Migration.username
        $User = $Runtime.username

        foreach ($Identifier in @(
            $Database,$Migrator,$User
        )) {
            if ($Identifier -notmatch '^[a-z][a-z0-9_]+$') {
                throw "Invalid database identifier."
            }
        }

        foreach ($Password in @(
            $Migration.password,$Runtime.password
        )) {
            if ($Password -notmatch '^[A-Za-z0-9+/=]{64}$') {
                throw "Unexpected credential format."
            }
        }

        Invoke-RecoverySql "postgres" @"
CREATE ROLE $Migrator LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE NOREPLICATION NOBYPASSRLS NOINHERIT PASSWORD '$($Migration.password)';
CREATE ROLE $User LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE NOREPLICATION NOBYPASSRLS NOINHERIT PASSWORD '$($Runtime.password)';
CREATE DATABASE $Database OWNER $Migrator;
REVOKE ALL ON DATABASE $Database FROM PUBLIC;
GRANT CONNECT ON DATABASE $Database TO $User;
"@ | Out-Null

        $Archive = $Report.Databases |
            Where-Object { $_.Database -eq $Database }

        if ($null -eq $Archive) {
            throw "Database archive metadata missing."
        }

        $File = Join-Path $Config.DatabaseBackup `
            ([IO.Path]::GetFileName($Archive.File))

        if (
            (Get-FileHash $File -Algorithm SHA256).Hash `
                -ne $Archive.SHA256
        ) {
            throw "Database archive integrity failure."
        }

        Push-Location (Split-Path $File -Parent)

        try {
            Invoke-DockerChecked @(
                "cp",
                "./$([IO.Path]::GetFileName($File))",
                "${Container}:/tmp/recovery.dump"
            ) | Out-Null
        }
        finally {
            Pop-Location
        }

        Invoke-DockerChecked @(
            "exec",$Container,
            "pg_restore",
            "--exit-on-error",
            "--no-owner",
            "--no-privileges",
            "--role=$Migrator",
            "-U",$Admin.username,
            "-d",$Database,
            "/tmp/recovery.dump"
        ) | Out-Null

        Invoke-RecoverySql $Database @"
ALTER SCHEMA public OWNER TO $Migrator;
REVOKE ALL ON SCHEMA public FROM PUBLIC;
GRANT USAGE ON SCHEMA public TO $User;
GRANT SELECT, INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA public TO $User;
GRANT USAGE, SELECT ON ALL SEQUENCES IN SCHEMA public TO $User;
ALTER DEFAULT PRIVILEGES FOR ROLE $Migrator IN SCHEMA public GRANT SELECT, INSERT, UPDATE, DELETE ON TABLES TO $User;
ALTER DEFAULT PRIVILEGES FOR ROLE $Migrator IN SCHEMA public GRANT USAGE, SELECT ON SEQUENCES TO $User;
REVOKE ALL ON TABLE public.flyway_schema_history FROM $User;
GRANT SELECT ON TABLE public.flyway_schema_history TO $User;
"@ | Out-Null

        $Tables = Invoke-RecoverySql $Database `
            "SELECT count(*) FROM pg_tables WHERE schemaname='public';"

        if ([int]$Tables -ne [int]$Archive.Tables) {
            throw "Restored table count mismatch."
        }

        Invoke-DockerChecked @(
            "exec",$Container,
            "rm","-f","/tmp/recovery.dump"
        ) | Out-Null

        $Results += [PSCustomObject]@{
            Database = $Database
            Tables = [int]$Tables
            ArchiveIntegrity = "PASS"
            Restoration = "PASS"
            RuntimeRoleRestored = $true
        }

        Write-Host "PASS: Restored $Database ($Tables tables)" `
            -ForegroundColor Green
    }

    $Results | Format-Table -AutoSize

    Write-Host "COORDINATED POSTGRESQL RESTORATION PASS" `
        -ForegroundColor Green

    # PostgreSQL remains available for the application recovery phase.

}
catch {
    if ($CreatedContainer) {
        docker rm -f $Container | Out-Null
    }

    if ($CreatedVolume) {
        docker volume rm $Volume | Out-Null
    }

    Remove-Item $Temporary -Recurse -Force `
        -ErrorAction SilentlyContinue

    throw
}