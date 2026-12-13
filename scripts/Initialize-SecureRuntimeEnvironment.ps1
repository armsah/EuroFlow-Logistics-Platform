$ErrorActionPreference = "Stop"

function Import-ContainerEnvironment {
    param(
        [string]$ContainerName,
        [string[]]$Names
    )

    $Raw = docker inspect $ContainerName

    if ($LASTEXITCODE -ne 0) {
        throw "Container unavailable: $ContainerName"
    }

    $Container = ($Raw | ConvertFrom-Json)[0]

    foreach ($Name in $Names) {
        $Entries = @(
            $Container.Config.Env |
                Where-Object { $_.StartsWith("$Name=") }
        )

        if ($Entries.Count -ne 1) {
            throw "Required variable unavailable: $Name"
        }

        $Value = $Entries[0].Substring($Name.Length + 1)

        if ([string]::IsNullOrWhiteSpace($Value)) {
            throw "Required variable empty: $Name"
        }

        [Environment]::SetEnvironmentVariable(
            $Name,
            $Value,
            "Process"
        )

        Write-Host "PASS: $Name restored"
    }
}

Import-ContainerEnvironment `
    -ContainerName "euroflow-postgres" `
    -Names @(
        "POSTGRES_DB",
        "POSTGRES_USER",
        "POSTGRES_PASSWORD"
    )

Import-ContainerEnvironment `
    -ContainerName "euroflow-logistics-platform-order-service-1" `
    -Names @(
        "JWT_ISSUER_URI",
        "JWT_JWK_SET_URI",
        "JWT_AUDIENCE"
    )

$Issuer = [uri]$env:JWT_ISSUER_URI

$env:ENTRA_TENANT_ID = $Issuer.AbsolutePath.Trim('/').Split('/')[0]
$env:ENTRA_API_CLIENT_ID = $env:JWT_AUDIENCE

$Raw = az ad app list `
    --display-name "EuroFlow-Dashboard-SPA" `
    --output json

if ($LASTEXITCODE -ne 0) {
    throw "Entra application lookup failed."
}

$Apps = @(
    ($Raw | ConvertFrom-Json) |
        Where-Object {
            $_.displayName -eq "EuroFlow-Dashboard-SPA"
        }
)

if ($Apps.Count -ne 1) {
    throw "Expected exactly one dashboard application."
}

$env:ENTRA_SPA_CLIENT_ID = $Apps[0].appId

$env:EUROFLOW_KAFKA_SECRETS = (
    Join-Path $env:LOCALAPPDATA "EuroFlow\kafka-ha-secrets"
).Replace('\','/')

$env:EUROFLOW_POSTGRES_SECRETS = (
    Join-Path $env:LOCALAPPDATA "EuroFlow\postgres-service-secrets"
).Replace('\','/')

$env:KAFKA_BOOTSTRAP_SERVERS = "kafka-1:29092,kafka-2:29092,kafka-3:29092"
$env:KAFKA_TOPIC_REPLICATION_FACTOR = "3"
$env:KAFKA_TOPIC_PARTITIONS = "3"
$env:KAFKA_MESSAGING_ENABLED = "true"
$env:KAFKA_LISTENER_ENABLED = "true"

foreach ($Directory in @(
    $env:EUROFLOW_KAFKA_SECRETS,
    $env:EUROFLOW_POSTGRES_SECRETS
)) {
    if (-not (Test-Path $Directory -PathType Container)) {
        throw "Required credential directory unavailable."
    }
}

Write-Host "SECURED RUNTIME ENVIRONMENT INITIALIZED" `
    -ForegroundColor Green