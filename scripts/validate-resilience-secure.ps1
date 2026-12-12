param(
    [ValidateRange(60, 600)]
    [int]$RecoveryTimeoutSeconds = 180
)

$ErrorActionPreference = "Stop"

$root = Split-Path $PSScriptRoot -Parent
$reportDirectory = Join-Path $root "resilience-reports"
$baseUrl = "http://127.0.0.1:4200"
$results = [System.Collections.Generic.List[object]]::new()

New-Item -ItemType Directory -Force -Path $reportDirectory | Out-Null


function Invoke-HaKafka {
    param([string[]]$Arguments)

    $PreviousPreference = $ErrorActionPreference

    try {
        $ErrorActionPreference = "Continue"

        docker compose -f docker-compose.kafka-ha.yml @Arguments

        if ($LASTEXITCODE -ne 0) {
            throw "Kafka HA operation failed: $Arguments"
        }
    }
    finally {
        $ErrorActionPreference = $PreviousPreference
    }
}

function Assert-HaKafkaHealthy {

    foreach ($Broker in @(
        "kafka-1",
        "kafka-2",
        "kafka-3"
    )) {
        $Container = docker compose `
            -f docker-compose.kafka-ha.yml `
            ps -q $Broker

        if ($LASTEXITCODE -ne 0 -or -not $Container) {
            throw "Kafka broker missing: $Broker"
        }

        $Health = docker inspect `
            --format '{{.State.Health.Status}}' `
            $Container

        if ($Health -ne "healthy") {
            throw "Kafka broker unhealthy: $Broker"
        }

        Write-Host "PASS: Healthy secured broker - $Broker" `
            -ForegroundColor Green
    }
}

function Invoke-Compose {
    param([string[]]$Arguments)

    if ($Arguments[0] -eq "up") {

        $Arguments = @($Arguments | Where-Object {
            $_ -ne "kafka"
        })

        foreach ($Service in @(
            "postgres",
            "order-service",
            "inventory-service",
            "shipment-service",
            "dashboard"
        )) {
            if ($Arguments -notcontains $Service) {
                $Arguments += $Service
            }
        }
    }

    docker compose -f docker-compose.yml -f docker-compose.override.yml -f docker-compose.kafka-secure.yml -f docker-compose.postgres-secure.yml --profile postgres @Arguments

    if ($LASTEXITCODE -ne 0) {
        throw "Docker Compose command failed: $Arguments"
    }
}

function Get-ServiceContainer {
    param([string]$Service)

    $id = docker compose -f docker-compose.yml -f docker-compose.override.yml -f docker-compose.kafka-secure.yml -f docker-compose.postgres-secure.yml --profile postgres ps -q $Service

    if ($LASTEXITCODE -ne 0 -or -not $id) {
        throw "Container not found: $Service"
    }

    return "$id".Trim()
}

function Wait-ServiceHealthy {
    param([string]$Service)

    $deadline = (Get-Date).AddSeconds($RecoveryTimeoutSeconds)

    do {
        $id = Get-ServiceContainer $Service

        $state = docker inspect `
            --format '{{if .State.Health}}{{.State.Health.Status}}{{else}}{{.State.Status}}{{end}}' `
            $id

        if ($LASTEXITCODE -eq 0 -and $state -eq "healthy") {
            return
        }

        Start-Sleep -Seconds 3

    } while ((Get-Date) -lt $deadline)

    throw "Service recovery timed out: $Service"
}

function Get-ApiStatus {
    param([string]$Path)

    try {
        $response = Invoke-WebRequest `
            -Uri "$baseUrl$Path" `
            -Headers $script:headers `
            -UseBasicParsing `
            -TimeoutSec 10

        return [int]$response.StatusCode
    } catch {
        if ($_.Exception.Response) {
            return [int]$_.Exception.Response.StatusCode
        }

        return 0
    }
}

function Wait-ApiHealthy {
    param([string]$Path)

    $deadline = (Get-Date).AddSeconds($RecoveryTimeoutSeconds)

    do {
        if ((Get-ApiStatus $Path) -eq 200) {
            return
        }

        Start-Sleep -Seconds 3

    } while ((Get-Date) -lt $deadline)

    throw "API recovery timed out: $Path"
}

function Assert-AllApis {
    foreach ($path in @(
        "/api/v1/orders",
        "/api/v1/inventory",
        "/api/v1/shipments"
    )) {
        Wait-ApiHealthy $path
    }
}

function Add-Result {
    param(
        [string]$Scenario,
        [double]$Seconds,
        [string]$Evidence
    )

    $results.Add([PSCustomObject]@{
        Scenario = $Scenario
        RecoverySeconds = [math]::Round($Seconds, 2)
        Result = "PASS"
        Evidence = $Evidence
    })

    Write-Host "PASS: $Scenario ($([math]::Round($Seconds, 2)) seconds)" `
        -ForegroundColor Green
}

function Invoke-ServiceInterruption {
    param(
        [string]$Service,
        [string]$Path
    )

    Write-Host "`nSCENARIO: $Service interruption" -ForegroundColor Cyan

    try {
        Invoke-Compose @("stop", $Service)

        $status = Get-ApiStatus $Path

        if ($status -eq 200) {
            throw "Expected interrupted API to become unavailable."
        }

        Write-Host "Interruption observed: HTTP $status"

        $timer = [System.Diagnostics.Stopwatch]::StartNew()

        Invoke-Compose @("start", $Service)

        Wait-ServiceHealthy $Service
        Wait-ApiHealthy $Path

        $timer.Stop()

        Assert-AllApis

        Add-Result `
            "$Service interruption and recovery" `
            $timer.Elapsed.TotalSeconds `
            "Outage HTTP $status; recovered HTTP 200; all APIs operational."
    } finally {
        Invoke-Compose @("start", $Service)
    }
}

Push-Location $root

try {
    if (-not $env:RESILIENCE_ACCESS_TOKEN) {
        $token = Read-Host "Enter Entra API access token" -AsSecureString

        $env:RESILIENCE_ACCESS_TOKEN = [System.Net.NetworkCredential]::new(
            "", $token
        ).Password
    }

    if ([string]::IsNullOrWhiteSpace($env:RESILIENCE_ACCESS_TOKEN)) {
        throw "Access token is required."
    }

    $script:headers = @{
        Authorization = "Bearer $env:RESILIENCE_ACCESS_TOKEN"
        Accept = "application/json"
    }

    Invoke-Compose @(
        "up", "-d", "--no-build", "--wait", "--wait-timeout", "120"
    )

    Assert-AllApis

    Write-Host "AUTHENTICATED BASELINE PASSED" -ForegroundColor Green

    Invoke-ServiceInterruption "order-service" "/api/v1/orders"
    Invoke-ServiceInterruption "inventory-service" "/api/v1/inventory"
    Invoke-ServiceInterruption "shipment-service" "/api/v1/shipments"

    Write-Host "`nSCENARIO: PostgreSQL outage" -ForegroundColor Cyan

    try {
        Invoke-Compose @("stop", "postgres")

        Start-Sleep -Seconds 5

        $outageStatus = Get-ApiStatus "/api/v1/orders"

        if ($outageStatus -eq 200) {
            throw "Expected database-dependent request to fail."
        }

        Write-Host "Database outage observed: HTTP $outageStatus"

        $timer = [System.Diagnostics.Stopwatch]::StartNew()

        Invoke-Compose @("start", "postgres")

        Wait-ServiceHealthy "postgres"
        Assert-AllApis

        $timer.Stop()

        Add-Result `
            "PostgreSQL outage and recovery" `
            $timer.Elapsed.TotalSeconds `
            "Database-dependent API failed during outage; all APIs recovered."
    } finally {
        Invoke-Compose @("start", "postgres")
    }

    Write-Host "`nSCENARIO: Kafka outage and transactional outbox recovery" `
        -ForegroundColor Cyan

    $sku = "RESILIENCE-" + [guid]::NewGuid().ToString("N").Substring(0, 12).ToUpper()

    $inventoryBody = @{
        sku = $sku
        initialQuantity = 100
    } | ConvertTo-Json -Compress

    $inventory = Invoke-RestMethod `
        -Method Post `
        -Uri "$baseUrl/api/v1/inventory" `
        -Headers $script:headers `
        -ContentType "application/json" `
        -Body $inventoryBody `
        -TimeoutSec 30

    if (-not $inventory.id) {
        throw "Inventory creation failed."
    }

    try {
        Invoke-HaKafka @("stop")

        $orderBody = @{
            customerReference = $sku
            sku = $sku
            quantity = 5
        } | ConvertTo-Json -Compress

        $order = Invoke-RestMethod `
            -Method Post `
            -Uri "$baseUrl/api/v1/orders" `
            -Headers $script:headers `
            -ContentType "application/json" `
            -Body $orderBody `
            -TimeoutSec 30

        if (-not $order.id) {
            throw "Order was not persisted during Kafka outage."
        }

        Write-Host "Order persisted successfully while Kafka was stopped."

        $persistedOrder = Invoke-RestMethod `
            -Uri "$baseUrl/api/v1/orders/$($order.id)" `
            -Headers $script:headers `
            -TimeoutSec 15

        if ("$($persistedOrder.id)" -ne "$($order.id)") {
            throw "Persisted order verification failed."
        }

        $shipmentPath = "/api/v1/shipments/orders/$($order.id)"
        $shipmentStatus = Get-ApiStatus $shipmentPath

        if ($shipmentStatus -ne 404) {
            throw "Expected shipment to be absent during Kafka outage; HTTP $shipmentStatus"
        }

        Write-Host "Shipment correctly absent during broker outage."

        $timer = [System.Diagnostics.Stopwatch]::StartNew()

        Invoke-HaKafka @("up", "-d", "--wait", "--wait-timeout", "240")

        Assert-HaKafkaHealthy
        Wait-ApiHealthy $shipmentPath

        $shipment = Invoke-RestMethod `
            -Uri "$baseUrl$shipmentPath" `
            -Headers $script:headers `
            -TimeoutSec 15

        if ("$($shipment.orderId)" -ne "$($order.id)") {
            throw "Recovered shipment references incorrect order."
        }

        $deadline = (Get-Date).AddSeconds($RecoveryTimeoutSeconds)
        $reserved = $false

        do {
            $item = Invoke-RestMethod `
                -Uri "$baseUrl/api/v1/inventory/$($inventory.id)" `
                -Headers $script:headers `
                -TimeoutSec 15

            $reserved = (
                $item.totalQuantity -eq 100 -and
                $item.reservedQuantity -eq 5 -and
                $item.availableQuantity -eq 95
            )

            if (-not $reserved) {
                Start-Sleep -Seconds 3
            }

        } while (-not $reserved -and (Get-Date) -lt $deadline)

        if (-not $reserved) {
            throw "Inventory reservation did not recover."
        }

        $timer.Stop()

        Add-Result `
            "Kafka outage and transactional outbox recovery" `
            $timer.Elapsed.TotalSeconds `
            "Order persisted during outage; shipment created and inventory reserved after recovery."

        Write-Host "`nSCENARIO: Recovered order fulfillment" -ForegroundColor Cyan

        $timer = [System.Diagnostics.Stopwatch]::StartNew()

        $transitions = @(
            @{ Action = "PREPARE"; Status = "READY_FOR_DISPATCH" },
            @{ Action = "DISPATCH"; Status = "IN_TRANSIT" },
            @{ Action = "OUT_FOR_DELIVERY"; Status = "OUT_FOR_DELIVERY" },
            @{ Action = "DELIVER"; Status = "DELIVERED" }
        )

        foreach ($transition in $transitions) {
            $body = @{
                action = $transition.Action
            } | ConvertTo-Json -Compress

            Invoke-RestMethod `
                -Method Post `
                -Uri "$baseUrl/api/v1/shipments/$($shipment.id)/actions" `
                -Headers $script:headers `
                -ContentType "application/json" `
                -Body $body `
                -TimeoutSec 30 | Out-Null

            $current = Invoke-RestMethod `
                -Uri "$baseUrl/api/v1/shipments/$($shipment.id)" `
                -Headers $script:headers `
                -TimeoutSec 15

            if ($current.status -ne $transition.Status) {
                throw "Unexpected shipment status: $($current.status)"
            }
        }

        $deadline = (Get-Date).AddSeconds($RecoveryTimeoutSeconds)
        $consistent = $false

        do {
            $finalOrder = Invoke-RestMethod `
                -Uri "$baseUrl/api/v1/orders/$($order.id)" `
                -Headers $script:headers `
                -TimeoutSec 15

            $finalInventory = Invoke-RestMethod `
                -Uri "$baseUrl/api/v1/inventory/$($inventory.id)" `
                -Headers $script:headers `
                -TimeoutSec 15

            $consistent = (
                $finalOrder.status -eq "DELIVERED" -and
                $finalInventory.totalQuantity -eq 95 -and
                $finalInventory.reservedQuantity -eq 0 -and
                $finalInventory.availableQuantity -eq 95
            )

            if (-not $consistent) {
                Start-Sleep -Seconds 3
            }

        } while (-not $consistent -and (Get-Date) -lt $deadline)

        if (-not $consistent) {
            throw "Recovered workflow failed final consistency validation."
        }

        $timer.Stop()

        Add-Result `
            "Recovered order fulfillment" `
            $timer.Elapsed.TotalSeconds `
            "Order DELIVERED; shipment DELIVERED; inventory 95 total, 0 reserved, 95 available."

    } finally {
        Invoke-HaKafka @("up", "-d", "--wait", "--wait-timeout", "240")
    }

    Assert-AllApis

    $results | Format-Table Scenario, RecoverySeconds, Result -AutoSize

    if ($results.Count -ne 6) {
        throw "Expected six successful resilience scenarios."
    }

    Write-Host "ALL SIX RESILIENCE SCENARIOS PASSED" -ForegroundColor Green

} finally {
    try {
        Invoke-Compose @(
            "up", "-d", "--no-build", "--wait", "--wait-timeout", "180"
        )
    } finally {
        $results.ToArray() |
            ConvertTo-Json -Depth 5 |
            Set-Content `
                (Join-Path $reportDirectory "resilience-secure-summary.json") `
                -Encoding UTF8

        Remove-Item Env:RESILIENCE_ACCESS_TOKEN -ErrorAction SilentlyContinue
        Remove-Variable headers -Scope Script -ErrorAction SilentlyContinue

        Pop-Location
    }
}
