param(
    [string]$Context = "kind-euroflow-ha-fresh"
)

$ErrorActionPreference = "Stop"

if ($Context -ne "kind-euroflow-ha-fresh") {
    throw "Only the fresh verification cluster is supported."
}

$Secrets = Join-Path $env:LOCALAPPDATA `
    "EuroFlow\kubernetes-postgres-fresh-secrets"

if (-not (Test-Path $Secrets)) {
    throw "Database credential directory missing."
}

function Assert-Native {
    param([string]$Operation)

    if ($LASTEXITCODE -ne 0) {
        throw "$Operation failed with exit code $LASTEXITCODE."
    }
}

$Pod = (
    kubectl --context $Context -n euroflow `
        get pods -l app=postgres `
        -o 'jsonpath={.items[0].metadata.name}'
).Trim()

Assert-Native "PostgreSQL pod resolution"

if (-not $Pod) {
    throw "PostgreSQL pod missing."
}

function Invoke-AdminSql {
    param(
        [string]$Database,
        [string]$Sql
    )

    if ($Database -notin @(
        "postgres",
        "euroflow_orders",
        "euroflow_inventory",
        "euroflow_shipments"
    )) {
        throw "Unsupported database."
    }

    $Command = 'export PGPASSWORD="$POSTGRES_PASSWORD"; exec psql -X -w -q -A -t -U "$POSTGRES_USER" -d ' +
        $Database +
        ' -v ON_ERROR_STOP=1'

    $PreviousPreference = $ErrorActionPreference

    try {
        $ErrorActionPreference = "Continue"

        $Result = $Sql |
            kubectl --context $Context `
                -n euroflow exec -i $Pod -- `
                sh -c $Command 2>&1

        $ExitCode = $LASTEXITCODE
    }
    finally {
        $ErrorActionPreference = $PreviousPreference
    }

    if ($ExitCode -ne 0) {
        throw "Administrative SQL failed for $Database. Exit code: $ExitCode."
    }

    return ($Result -join "`n").Trim()
}

$AdminIdentity = Invoke-AdminSql `
    -Database postgres `
    -Sql "SELECT current_user;"

if ($AdminIdentity -ne "euroflow_admin") {
    throw "Unexpected administrative identity."
}

$Existing = Invoke-AdminSql `
    -Database postgres `
    -Sql @"
SELECT count(*)
FROM pg_database
WHERE datname IN (
    'euroflow_orders',
    'euroflow_inventory',
    'euroflow_shipments'
);
"@

if ($Existing -ne "0") {
    throw "Application databases already exist. Refusing fresh initialization."
}

$ExistingRoles = Invoke-AdminSql `
    -Database postgres `
    -Sql @"
SELECT count(*)
FROM pg_roles
WHERE rolname IN (
    'order_migrator',
    'order_service',
    'inventory_migrator',
    'inventory_service',
    'shipment_migrator',
    'shipment_service'
);
"@

if ($ExistingRoles -ne "0") {
    throw "Application roles already exist. Refusing fresh initialization."
}

foreach ($Service in @("order", "inventory", "shipment")) {

    Write-Host "`n=== $Service DATABASE INITIALIZATION ===" `
        -ForegroundColor Cyan

    $Migration = Get-Content `
        (Join-Path $Secrets "$Service-migration.json") `
        -Raw | ConvertFrom-Json

    $Runtime = Get-Content `
        (Join-Path $Secrets "$Service-runtime.json") `
        -Raw | ConvertFrom-Json

    $Database = switch ($Service) {
        "order"     { "euroflow_orders" }
        "inventory" { "euroflow_inventory" }
        "shipment"  { "euroflow_shipments" }
    }

    $Migrator = "${Service}_migrator"
    $RuntimeRole = "${Service}_service"

    if (
        $Migration.username -ne $Migrator -or
        $Runtime.username -ne $RuntimeRole -or
        $Migration.database -ne $Database -or
        $Runtime.database -ne $Database
    ) {
        throw "Credential identity mismatch."
    }

    foreach ($Password in @(
        $Migration.password,
        $Runtime.password
    )) {
        if ($Password -notmatch '^[A-Za-z0-9+/=]{64}$') {
            throw "Unexpected generated password format."
        }
    }

    $Sql = @"
BEGIN;

SET LOCAL password_encryption = 'scram-sha-256';

CREATE ROLE $Migrator
    LOGIN
    NOSUPERUSER
    NOCREATEDB
    NOCREATEROLE
    NOREPLICATION
    NOBYPASSRLS
    NOINHERIT
    PASSWORD '$($Migration.password)';

CREATE ROLE $RuntimeRole
    LOGIN
    NOSUPERUSER
    NOCREATEDB
    NOCREATEROLE
    NOREPLICATION
    NOBYPASSRLS
    NOINHERIT
    PASSWORD '$($Runtime.password)';

COMMIT;
"@

    $null = Invoke-AdminSql `
        -Database postgres `
        -Sql $Sql

    Remove-Variable Sql,Migration,Runtime,Password

    Write-Host "PASS: Dedicated migration and runtime roles created"

    $null = Invoke-AdminSql `
        -Database postgres `
        -Sql "CREATE DATABASE $Database OWNER $Migrator;"

    $null = Invoke-AdminSql `
        -Database postgres `
        -Sql @"
REVOKE ALL ON DATABASE $Database FROM PUBLIC;
GRANT CONNECT ON DATABASE $Database TO $RuntimeRole;
"@

    Write-Host "PASS: Database ownership and connection isolation configured"

    $null = Invoke-AdminSql `
        -Database $Database `
        -Sql @"
BEGIN;

ALTER SCHEMA public OWNER TO $Migrator;

REVOKE ALL ON SCHEMA public FROM PUBLIC;
REVOKE ALL ON SCHEMA public FROM $RuntimeRole;

GRANT USAGE ON SCHEMA public TO $RuntimeRole;

ALTER DEFAULT PRIVILEGES
    FOR ROLE $Migrator
    IN SCHEMA public
    GRANT SELECT, INSERT, UPDATE, DELETE
    ON TABLES TO $RuntimeRole;

ALTER DEFAULT PRIVILEGES
    FOR ROLE $Migrator
    IN SCHEMA public
    GRANT USAGE, SELECT
    ON SEQUENCES TO $RuntimeRole;

COMMIT;
"@

    Write-Host "PASS: Runtime DML and sequence privileges configured"

    $Result = Invoke-AdminSql `
        -Database $Database `
        -Sql @"
SELECT
    has_schema_privilege('$RuntimeRole', 'public', 'USAGE'),
    has_schema_privilege('$RuntimeRole', 'public', 'CREATE'),
    has_database_privilege('$RuntimeRole', '$Database', 'CONNECT'),
    has_database_privilege('$RuntimeRole', '$Database', 'CREATE'),
    has_database_privilege('$RuntimeRole', '$Database', 'TEMPORARY');
"@

    if ($Result -ne "t|f|t|f|f") {
        throw "Runtime privilege validation failed: $Service"
    }

    Write-Host "PASS: Runtime schema and database restrictions verified" `
        -ForegroundColor Green
}

Write-Host "`n=== CROSS-DATABASE PRIVILEGE MATRIX ===" `
    -ForegroundColor Cyan

$Services = @{
    order     = "euroflow_orders"
    inventory = "euroflow_inventory"
    shipment  = "euroflow_shipments"
}

$Passed = 0

foreach ($Service in $Services.Keys) {

    foreach ($Mode in @("migrator", "service")) {

        $Role = "${Service}_$Mode"

        foreach ($Target in $Services.Keys) {

            $Database = $Services[$Target]

            $Actual = Invoke-AdminSql `
                -Database postgres `
                -Sql "SELECT has_database_privilege('$Role', '$Database', 'CONNECT');"

            $Expected = if ($Service -eq $Target) {
                "t"
            }
            else {
                "f"
            }

            if ($Actual -ne $Expected) {
                throw "Unexpected database access: $Role -> $Database"
            }

            $Passed++

            Write-Host "PASS: $Role -> $Database = $Actual"
        }
    }
}

if ($Passed -ne 18) {
    throw "Incomplete database privilege matrix."
}

Write-Host "`n=== ROLE ATTRIBUTE VERIFICATION ===" `
    -ForegroundColor Cyan

$Restricted = Invoke-AdminSql `
    -Database postgres `
    -Sql @"
SELECT count(*)
FROM pg_roles
WHERE rolname IN (
    'order_migrator',
    'order_service',
    'inventory_migrator',
    'inventory_service',
    'shipment_migrator',
    'shipment_service'
)
AND rolcanlogin
AND NOT rolsuper
AND NOT rolcreatedb
AND NOT rolcreaterole
AND NOT rolreplication
AND NOT rolbypassrls
AND NOT rolinherit;
"@

if ($Restricted -ne "6") {
    throw "Role restriction verification failed."
}

$ScramRoles = Invoke-AdminSql `
    -Database postgres `
    -Sql @"
SELECT count(*)
FROM pg_authid
WHERE rolname IN (
    'order_migrator',
    'order_service',
    'inventory_migrator',
    'inventory_service',
    'shipment_migrator',
    'shipment_service'
)
AND rolpassword LIKE 'SCRAM-SHA-256%';
"@

if ($ScramRoles -ne "6") {
    throw "SCRAM credential verification failed."
}

Write-Host "PASS: All six roles restricted"
Write-Host "PASS: All six password verifiers use SCRAM-SHA-256"
Write-Host "PASS: All 18 database privilege matrix tests"

Write-Host "`n=== FINAL RESULTS ===" -ForegroundColor Cyan

Write-Host "PASS: Three independent application databases created" `
    -ForegroundColor Green

Write-Host "PASS: Dedicated migration identities configured" `
    -ForegroundColor Green

Write-Host "PASS: Least-privilege runtime identities configured" `
    -ForegroundColor Green

Write-Host "PASS: Cross-database application isolation verified" `
    -ForegroundColor Green