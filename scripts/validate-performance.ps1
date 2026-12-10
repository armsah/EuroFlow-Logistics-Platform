param(
    [ValidateSet("smoke", "load", "stress", "all")]
    [string]$Profile = "all"
)

$ErrorActionPreference = "Stop"

$root = Split-Path $PSScriptRoot -Parent
$tests = Join-Path $root "tests/performance"
$reports = Join-Path $root "performance-reports"

New-Item -ItemType Directory -Force -Path $reports | Out-Null

$profiles = if ($Profile -eq "all") {
    @("smoke", "load", "stress")
} else {
    @($Profile)
}

try {
    if (-not $env:K6_ACCESS_TOKEN) {
        $token = Read-Host "Enter Entra API access token" -AsSecureString

        $env:K6_ACCESS_TOKEN = [System.Net.NetworkCredential]::new(
            "", $token
        ).Password
    }

    if ([string]::IsNullOrWhiteSpace($env:K6_ACCESS_TOKEN)) {
        throw "A valid Entra API access token is required."
    }

    $env:K6_BASE_URL = "http://host.docker.internal:4200"

    foreach ($current in $profiles) {
        $env:K6_PROFILE = $current

        Remove-Item `
            (Join-Path $reports "$current-summary.json"), `
            (Join-Path $reports "$current-summary.txt") `
            -ErrorAction SilentlyContinue

        Write-Host "`nPERFORMANCE PROFILE: $current" -ForegroundColor Cyan

        docker run --rm `
            --user "0:0" `
            -e K6_ACCESS_TOKEN `
            -e K6_BASE_URL `
            -e K6_PROFILE `
            --mount "type=bind,source=$tests,target=/tests,readonly" `
            --mount "type=bind,source=$reports,target=/reports" `
            grafana/k6:1.5.0 `
            run /tests/logistics-api.js

        if ($LASTEXITCODE -ne 0) {
            throw "Performance thresholds failed: $current"
        }

        $report = Join-Path $reports "$current-summary.json"

        if (-not (Test-Path $report)) {
            throw "Performance report missing: $current"
        }

        $result = Get-Content $report -Raw | ConvertFrom-Json

        if (@($result.thresholds).Count -eq 0) {
            throw "No performance thresholds recorded: $current"
        }

        $failed = @(
            $result.thresholds |
                Where-Object { $_.passed -ne $true }
        )

        if ($failed.Count -gt 0) {
            throw "Performance report contains failed thresholds."
        }

        Write-Host "$current PERFORMANCE GATE PASSED" -ForegroundColor Green

        Start-Sleep -Seconds 5
    }

    Write-Host "`nALL REQUESTED PERFORMANCE GATES PASSED" -ForegroundColor Green
} finally {
    Remove-Item Env:K6_ACCESS_TOKEN -ErrorAction SilentlyContinue
    Remove-Item Env:K6_BASE_URL -ErrorAction SilentlyContinue
    Remove-Item Env:K6_PROFILE -ErrorAction SilentlyContinue
}
