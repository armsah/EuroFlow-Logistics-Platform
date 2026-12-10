$ErrorActionPreference = "Stop"

Push-Location (Split-Path $PSScriptRoot -Parent)

try {
    docker compose config --quiet

    if ($LASTEXITCODE -ne 0) {
        throw "Compose configuration invalid."
    }

    $services = @(
        "postgres",
        "kafka",
        "order-service",
        "inventory-service",
        "shipment-service",
        "dashboard"
    )

    foreach ($service in $services) {
        $containerId = docker compose ps -q $service

        if (-not $containerId) {
            throw "Missing container: $service"
        }

        $metadata = (
            docker inspect $containerId | ConvertFrom-Json
        )[0]

        if (
            -not $metadata.State.Running -or
            $metadata.State.Health.Status -ne "healthy"
        ) {
            throw "Service is unhealthy: $service"
        }

        Write-Host "$service HEALTHY" -ForegroundColor Green
    }

    $dashboardPort = docker compose port dashboard 8080

    if ($LASTEXITCODE -ne 0 -or $dashboardPort -notmatch ':(\d+)$') {
        throw "Dashboard port discovery failed."
    }

    $baseUrl = "http://localhost:$($Matches[1])"

    $health = Invoke-WebRequest `
        -Uri "$baseUrl/healthz" `
        -UseBasicParsing `
        -TimeoutSec 15

    if ($health.Content.Trim() -ne "UP") {
        throw "Dashboard health endpoint failed."
    }

    foreach ($route in @(
        "/api/v1/orders",
        "/api/v1/inventory",
        "/api/v1/shipments"
    )) {
        $status = 0

        try {
            $response = Invoke-WebRequest `
                -Uri "$baseUrl$route" `
                -UseBasicParsing `
                -TimeoutSec 15 `
                -ErrorAction Stop

            $status = [int]$response.StatusCode
        }
        catch {
            if ($_.Exception.Response) {
                $status = [int]$_.Exception.Response.StatusCode
            }
            else {
                throw
            }
        }

        if ($status -ne 401) {
            throw "Unexpected HTTP status for $route : $status"
        }

        Write-Host "$route AUTHENTICATION ENFORCED" `
            -ForegroundColor Green
    }

    Write-Host "EUROFLOW COMPOSE VALIDATION PASSED" `
        -ForegroundColor Green
}
finally {
    Pop-Location
}
