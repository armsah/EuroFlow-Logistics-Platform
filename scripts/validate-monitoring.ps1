$ErrorActionPreference = "Stop"

Push-Location (Join-Path $PSScriptRoot "..")

try {
    $compose = @(
        "-f", "docker-compose.yml",
        "-f", "docker-compose.override.yml",
        "-f", "docker-compose.observability.yml",
        "-f", "docker-compose.monitoring.yml"
    )

    docker compose @compose config --quiet

    if ($LASTEXITCODE -ne 0) {
        throw "Invalid Compose configuration."
    }

    $services = @(
        "postgres",
        "kafka",
        "order-service",
        "inventory-service",
        "shipment-service",
        "dashboard",
        "tempo",
        "otel-collector",
        "prometheus",
        "grafana"
    )

    foreach ($service in $services) {
        $id = docker compose @compose ps -q $service

        if (-not $id) {
            throw "Container missing: $service"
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

    $targets = Invoke-RestMethod `
        "http://localhost:9090/api/v1/targets"

    $active = @($targets.data.activeTargets)

    if ($active.Count -ne 5) {
        throw "Expected five scrape targets."
    }

    foreach ($target in $active) {
        if ($target.health -ne "up") {
            throw "Scrape target down: $($target.labels.job)"
        }

        Write-Host "$($target.labels.job) UP" `
            -ForegroundColor Green
    }

    $metrics = @(
        "jvm_memory_used_bytes",
        "jvm_threads_live_threads",
        "process_cpu_usage",
        "http_server_requests_seconds_count",
        "http_server_requests_seconds_bucket",
        "hikaricp_connections_active",
        "hikaricp_connections_max",
        "kafka_producer_record_send_rate",
        "kafka_consumer_fetch_manager_records_consumed_rate",
        "kafka_producer_record_error_rate",
        "kafka_producer_record_retry_rate",
        "kafka_consumer_fetch_manager_records_lag_max",
        "kafka_producer_request_latency_avg"
    )

    foreach ($metric in $metrics) {
        $query = [uri]::EscapeDataString($metric)

        $result = Invoke-RestMethod `
            "http://localhost:9090/api/v1/query?query=$query"

        $count = @($result.data.result).Count

        if ($count -eq 0) {
            throw "Metric missing: $metric"
        }

        Write-Host "$metric VERIFIED ($count series)" `
            -ForegroundColor Green
    }

    $rules = Invoke-RestMethod `
        "http://localhost:9090/api/v1/rules"

    $alertRules = @(
        $rules.data.groups |
            ForEach-Object { $_.rules } |
            Where-Object { $_.type -eq "alerting" }
    )

    if ($alertRules.Count -ne 5) {
        throw "Expected five alerting rules."
    }

    foreach ($rule in $alertRules) {
        if ($rule.health -ne "ok") {
            throw "Alert rule unhealthy: $($rule.name)"
        }

        Write-Host "$($rule.name) HEALTHY" `
            -ForegroundColor Green
    }

    $passwordLine = Get-Content .env |
        Where-Object {
            $_ -match '^GRAFANA_ADMIN_PASSWORD='
        } |
        Select-Object -First 1

    if (-not $passwordLine) {
        throw "Grafana administrator password missing."
    }

    $password = $passwordLine.Substring(
        "GRAFANA_ADMIN_PASSWORD=".Length
    )

    $authorization = [Convert]::ToBase64String(
        [Text.Encoding]::UTF8.GetBytes("admin:$password")
    )

    $headers = @{
        Authorization = "Basic $authorization"
    }

    $health = Invoke-RestMethod `
        "http://localhost:3000/api/datasources/uid/euroflow-prometheus/health" `
        -Headers $headers

    if ($health.status -ne "OK") {
        throw "Prometheus data source unhealthy."
    }

    Write-Host "PROMETHEUS DATA SOURCE HEALTHY" `
        -ForegroundColor Green

    $tempo = Invoke-RestMethod `
        "http://localhost:3000/api/datasources/uid/euroflow-tempo" `
        -Headers $headers

    if (
        $tempo.type -ne "tempo" -or
        $tempo.url -ne "http://tempo:3200"
    ) {
        throw "Invalid Tempo data source configuration."
    }

    $response = Invoke-WebRequest `
        "http://localhost:3000/api/datasources/proxy/uid/euroflow-tempo/api/search?limit=1" `
        -Headers $headers `
        -UseBasicParsing `
        -TimeoutSec 15

    if ($response.StatusCode -ne 200) {
        throw "Tempo proxy connectivity failed."
    }

    Write-Host "TEMPO DATA SOURCE CONNECTIVITY VERIFIED" `
        -ForegroundColor Green

    $totalPanels = 0

    foreach ($uid in @(
        "euroflow-platform",
        "euroflow-runtime",
        "euroflow-messaging"
    )) {
        $response = Invoke-RestMethod `
            "http://localhost:3000/api/dashboards/uid/$uid" `
            -Headers $headers

        $panels = @($response.dashboard.panels)
        $totalPanels += $panels.Count

        foreach ($panel in $panels) {
            foreach ($target in $panel.targets) {
                $query = [uri]::EscapeDataString($target.expr)

                $result = Invoke-RestMethod `
                    "http://localhost:9090/api/v1/query?query=$query"

                if ($result.status -ne "success") {
                    throw "Invalid dashboard query: $($panel.title)"
                }
            }
        }

        Write-Host "$uid VERIFIED ($($panels.Count) panels)" `
            -ForegroundColor Green
    }

    if ($totalPanels -ne 24) {
        throw "Expected 24 dashboard panels."
    }

    Write-Host "EUROFLOW MONITORING VALIDATION PASSED" `
        -ForegroundColor Green
}
finally {
    Pop-Location
}
