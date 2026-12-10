$ErrorActionPreference = "Stop"

$root = Split-Path $PSScriptRoot -Parent

$modules = @(
    "event-contracts",
    "order-service",
    "inventory-service",
    "shipment-service"
)

$totalCovered = 0
$totalMissed = 0
$failed = @()

foreach ($module in $modules) {
    $path = Join-Path $root "backend/$module/target/site/jacoco/jacoco.xml"

    if (-not (Test-Path $path)) {
        throw "Missing coverage report: $module"
    }

    [xml]$report = Get-Content $path -Raw

    $counter = $report.report.counter |
        Where-Object { $_.type -eq "LINE" }

    if (-not $counter) {
        throw "Missing line coverage: $module"
    }

    $covered = [int]$counter.covered
    $missed = [int]$counter.missed
    $total = $covered + $missed

    if ($total -eq 0) {
        throw "Empty coverage report: $module"
    }

    $coverage = 100.0 * $covered / $total

    $totalCovered += $covered
    $totalMissed += $missed

    Write-Host ("{0}: {1:N2}%" -f $module, $coverage)

    if ($coverage -lt 80) {
        $failed += $module
    }
}

$aggregate = 100.0 * $totalCovered / ($totalCovered + $totalMissed)

Write-Host ("AGGREGATE BACKEND COVERAGE: {0:N2}%" -f $aggregate)

if ($failed.Count -gt 0) {
    throw "Coverage below 80 percent: $($failed -join ', ')"
}

Write-Host "BACKEND COVERAGE QUALITY GATE PASSED" -ForegroundColor Green
