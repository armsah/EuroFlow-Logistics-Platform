$ErrorActionPreference = "Stop"

Push-Location (Join-Path $PSScriptRoot "..")

try {
    $compose = @(
        "-f", "docker-compose.yml",
        "-f", "docker-compose.override.yml",
        "-f", "docker-compose.observability.yml"
    )

    docker compose @compose config --quiet

    if ($LASTEXITCODE -ne 0) {
        throw "Invalid observability Compose configuration."
    }

    $services = @(
        "postgres",
        "kafka",
        "order-service",
        "inventory-service",
        "shipment-service",
        "dashboard",
        "tempo",
        "otel-collector"
    )

    foreach ($service in $services) {
        $id = docker compose @compose ps -q $service

        if (-not $id) {
            throw "Missing container: $service"
        }

        $metadata = (docker inspect $id | ConvertFrom-Json)[0]

        if (-not $metadata.State.Running) {
            throw "Container not running: $service"
        }

        if ($metadata.State.Health -and
            $metadata.State.Health.Status -ne "healthy") {
            throw "Container unhealthy: $service"
        }

        Write-Host "$service RUNNING" -ForegroundColor Green
    }

    foreach ($endpoint in @(
        "http://localhost:3200/ready",
        "http://localhost:13133/"
    )) {
        $response = Invoke-WebRequest `
            -Uri $endpoint `
            -UseBasicParsing `
            -TimeoutSec 15

        if ($response.StatusCode -ne 200) {
            throw "Observability endpoint unavailable: $endpoint"
        }

        Write-Host "$endpoint READY" -ForegroundColor Green
    }

    $portMapping = docker compose @compose port dashboard 8080

    if ($portMapping -notmatch ':(\d+)$') {
        throw "Unable to resolve dashboard port."
    }

    $dashboardPort = $Matches[1]

    $routes = [ordered]@{
        "/api/v1/orders" = "euroflow-order-service"
        "/api/v1/inventory" = "euroflow-inventory-service"
        "/api/v1/shipments" = "euroflow-shipment-service"
    }

    foreach ($route in $routes.Keys) {
        $traceId = [guid]::NewGuid().ToString("N")
        $spanId = [guid]::NewGuid().ToString("N").Substring(0,16)

        $status = 0

        try {
            $response = Invoke-WebRequest `
                -Uri "http://localhost:$dashboardPort$route" `
                -Headers @{
                    traceparent = "00-$traceId-$spanId-01"
                } `
                -UseBasicParsing `
                -TimeoutSec 15

            $status = [int]$response.StatusCode
        }
        catch {
            if (-not $_.Exception.Response) {
                throw
            }

            $status = [int]$_.Exception.Response.StatusCode
        }

        if ($status -ne 401) {
            throw "Unexpected HTTP status for ${route}: $status"
        }

        $deadline = (Get-Date).AddSeconds(90)
        $verified = $false

        do {
            try {
                $trace = Invoke-RestMethod `
                    -Uri "http://localhost:3200/api/traces/$traceId" `
                    -Headers @{ Accept = "application/json" } `
                    -TimeoutSec 10

                foreach ($batch in @($trace.batches) + @($trace.resourceSpans)) {
                    if (-not $batch) {
                        continue
                    }

                    $serviceName = (
                        $batch.resource.attributes |
                            Where-Object {
                                $_.key -eq "service.name"
                            }
                    ).value.stringValue

                    if ($serviceName -ne $routes[$route]) {
                        continue
                    }

                    foreach ($scope in $batch.scopeSpans) {
                        foreach ($span in $scope.spans) {
                            if (
                                $span.attributes.key -contains "http.request.method" -or
                                $span.attributes.key -contains "http.method"
                            ) {
                                $verified = $true
                            }
                        }
                    }
                }
            }
            catch {
                $verified = $false
            }

            if (-not $verified) {
                Start-Sleep -Seconds 3
            }

        } while (-not $verified -and (Get-Date) -lt $deadline)

        if (-not $verified) {
            throw "Trace verification failed: $route"
        }

        Write-Host "$route HTTP 401 TRACE VERIFIED: $traceId" `
            -ForegroundColor Green
    }

    Write-Host "OBSERVABILITY VALIDATION PASSED" `
        -ForegroundColor Green
}
finally {
    Pop-Location
}
