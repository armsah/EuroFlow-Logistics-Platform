$ErrorActionPreference = "Stop"

Push-Location (Join-Path $PSScriptRoot "..")

try {
    $compose = @(
        "-f", "docker-compose.yml",
        "-f", "docker-compose.override.yml",
        "-f", "docker-compose.observability.yml",
        "-f", "docker-compose.monitoring.yml",
        "-f", "docker-compose.logging.yml"
    )

    docker compose @compose config --quiet

    if ($LASTEXITCODE -ne 0) {
        throw "Compose configuration invalid."
    }

    $services = @(
        "postgres", "kafka",
        "order-service", "inventory-service", "shipment-service",
        "dashboard", "tempo", "otel-collector",
        "prometheus", "grafana", "loki"
    )

    foreach ($service in $services) {
        $id = docker compose @compose ps -q $service

        if (-not $id) {
            throw "Missing container: $service"
        }

        $metadata = (docker inspect $id | ConvertFrom-Json)[0]

        if (-not $metadata.State.Running) {
            throw "Container stopped: $service"
        }

        if (
            $metadata.State.Health -and
            $metadata.State.Health.Status -ne "healthy"
        ) {
            throw "Unhealthy container: $service"
        }

        Write-Host "$service RUNNING" -ForegroundColor Green
    }

    $ready = $false

    for ($i = 0; $i -lt 30; $i++) {
        try {
            $response = Invoke-WebRequest `
                "http://localhost:3100/ready" `
                -UseBasicParsing -TimeoutSec 5

            if ($response.StatusCode -eq 200) {
                $ready = $true
                break
            }
        }
        catch {
            Start-Sleep -Seconds 5
        }
    }

    if (-not $ready) {
        throw "Loki readiness timeout."
    }

    Write-Host "LOKI READY" -ForegroundColor Green

    foreach ($service in @(
        "euroflow-order-service",
        "euroflow-inventory-service",
        "euroflow-shipment-service"
    )) {
        $query = [uri]::EscapeDataString(
            '{service_name="' + $service + '"}'
        )

        $response = Invoke-RestMethod `
            "http://localhost:3100/loki/api/v1/query_range?query=$query&limit=100"

        if (@($response.data.result).Count -eq 0) {
            throw "No centralized logs: $service"
        }

        Write-Host "$service LOG INGESTION VERIFIED" `
            -ForegroundColor Green
    }

    $line = Get-Content .env |
        Where-Object { $_ -match '^GRAFANA_ADMIN_PASSWORD=' } |
        Select-Object -First 1

    if (-not $line) {
        throw "Grafana password missing."
    }

    $password = $line.Substring("GRAFANA_ADMIN_PASSWORD=".Length)

    $headers = @{
        Authorization = "Basic " + [Convert]::ToBase64String(
            [Text.Encoding]::UTF8.GetBytes("admin:$password")
        )
    }

    $source = Invoke-RestMethod `
        "http://localhost:3000/api/datasources/uid/euroflow-loki" `
        -Headers $headers

    if ($source.type -ne "loki" -or $source.url -ne "http://loki:3100") {
        throw "Invalid Loki data source."
    }

    $health = Invoke-RestMethod `
        "http://localhost:3000/api/datasources/uid/euroflow-loki/health" `
        -Headers $headers

    if ($health.status -ne "OK") {
        throw "Loki data source unhealthy."
    }

    $tempo = Invoke-RestMethod `
        "http://localhost:3000/api/datasources/uid/euroflow-tempo" `
        -Headers $headers

    if ($tempo.jsonData.tracesToLogsV2.datasourceUid -ne "euroflow-loki") {
        throw "Trace-to-log configuration missing."
    }

    $derived = @(
        $source.jsonData.derivedFields |
            Where-Object { $_.datasourceUid -eq "euroflow-tempo" }
    )

    if ($derived.Count -eq 0) {
        throw "Log-to-trace configuration missing."
    }

    $dashboard = Invoke-RestMethod `
        "http://localhost:3000/api/dashboards/uid/euroflow-logging" `
        -Headers $headers

    if (@($dashboard.dashboard.panels).Count -ne 4) {
        throw "Logging dashboard panel count invalid."
    }

    foreach ($panel in $dashboard.dashboard.panels) {
        foreach ($target in $panel.targets) {
            $query = [uri]::EscapeDataString($target.expr)

            $result = Invoke-RestMethod `
                "http://localhost:3100/loki/api/v1/query_range?query=$query&limit=20&step=60"

            if ($result.status -ne "success") {
                throw "LogQL query failed: $($panel.title)"
            }
        }

        Write-Host "$($panel.title) VERIFIED" -ForegroundColor Green
    }

    Write-Host "GRAFANA LOKI DATA SOURCE VERIFIED" -ForegroundColor Green
    Write-Host "TRACE-LOG CONFIGURATION VERIFIED" -ForegroundColor Green
    Write-Host "EUROFLOW LOGGING VALIDATION PASSED" -ForegroundColor Green
}
finally {
    Pop-Location
}
