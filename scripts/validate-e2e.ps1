param(
    [switch]$Authenticated
)

$ErrorActionPreference = "Stop"
$root = Split-Path $PSScriptRoot -Parent

Push-Location (Join-Path $root "frontend/euroflow-dashboard")

try {
    $env:E2E_BASE_URL = "http://127.0.0.1:4200"

    npm run test:e2e -- --project=chromium

    if ($LASTEXITCODE -ne 0) {
        throw "Public E2E validation failed."
    }

    if ($Authenticated) {
        if (-not $env:E2E_ACCESS_TOKEN) {
            $token = Read-Host "Enter Entra API access token" -AsSecureString

            $env:E2E_ACCESS_TOKEN = [System.Net.NetworkCredential]::new(
                "", $token
            ).Password
        }

        if ([string]::IsNullOrWhiteSpace($env:E2E_ACCESS_TOKEN)) {
            throw "Access token is required."
        }

        npm run test:e2e:authenticated

        if ($LASTEXITCODE -ne 0) {
            throw "Authenticated E2E validation failed."
        }

        Write-Host "AUTHENTICATED E2E PASSED" -ForegroundColor Green
    } else {
        Write-Host "Authenticated tests not requested." -ForegroundColor Yellow
    }

    Write-Host "E2E VALIDATION PASSED" -ForegroundColor Green
} finally {
    Remove-Item Env:E2E_BASE_URL -ErrorAction SilentlyContinue
    Remove-Item Env:E2E_ACCESS_TOKEN -ErrorAction SilentlyContinue
    Pop-Location
}
