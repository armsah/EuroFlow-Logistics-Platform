param(
    [Parameter(Mandatory = $true)]
    [string]$Context
)

$ErrorActionPreference = "Stop"

Push-Location (Join-Path $PSScriptRoot "..")

try {
    if (-not (Test-Path .env)) {
        throw ".env file missing."
    }

    $values = @{}

    foreach ($line in Get-Content .env) {
        if ($line -match '^\s*([A-Za-z_][A-Za-z0-9_]*)=(.*)$') {
            $values[$Matches[1]] = $Matches[2].Trim()
        }
    }

    $backendKeys = @(
        "POSTGRES_USER",
        "POSTGRES_PASSWORD",
        "JWT_ISSUER_URI",
        "JWT_JWK_SET_URI",
        "JWT_AUDIENCE"
    )

    $dashboardKeys = @(
        "ENTRA_TENANT_ID",
        "ENTRA_SPA_CLIENT_ID",
        "ENTRA_API_CLIENT_ID"
    )

    foreach ($key in ($backendKeys + $dashboardKeys)) {
        if ([string]::IsNullOrWhiteSpace($values[$key])) {
            throw "Required configuration missing: $key"
        }
    }

    foreach ($key in $dashboardKeys) {
        $parsed = [guid]::Empty

        if (-not [guid]::TryParse($values[$key], [ref]$parsed)) {
            throw "Invalid UUID: $key"
        }
    }

    kubectl --context $Context apply `
        -f infra/kubernetes/base/namespace.yml

    if ($LASTEXITCODE -ne 0) {
        throw "Namespace initialization failed."
    }

    $secretData = @{}

    foreach ($key in $backendKeys) {
        $secretData[$key] = [Convert]::ToBase64String(
            [Text.Encoding]::UTF8.GetBytes($values[$key])
        )
    }

    $secret = @{
        apiVersion = "v1"
        kind = "Secret"
        metadata = @{
            name = "euroflow-backend-secrets"
            namespace = "euroflow"
        }
        type = "Opaque"
        data = $secretData
    }

    $secret | ConvertTo-Json -Depth 10 -Compress |
        kubectl --context $Context apply `
            --server-side `
            --field-manager=euroflow-config `
            -f -

    if ($LASTEXITCODE -ne 0) {
        throw "Secret initialization failed."
    }

    $dashboardData = @{}

    foreach ($key in $dashboardKeys) {
        $dashboardData[$key] = $values[$key]
    }

    $config = @{
        apiVersion = "v1"
        kind = "ConfigMap"
        metadata = @{
            name = "euroflow-dashboard-config"
            namespace = "euroflow"
        }
        data = $dashboardData
    }

    $config | ConvertTo-Json -Depth 10 -Compress |
        kubectl --context $Context apply -f -

    if ($LASTEXITCODE -ne 0) {
        throw "Dashboard configuration failed."
    }

    Write-Host "KUBERNETES RUNTIME CONFIGURATION INITIALIZED" `
        -ForegroundColor Green
}
finally {
    Pop-Location
}
