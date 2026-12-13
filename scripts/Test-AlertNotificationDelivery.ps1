$ErrorActionPreference = "Stop"

Set-Location (git rev-parse --show-toplevel).Trim()

$Container = "euroflow-logistics-platform-prometheus-1"

$RunId = [Guid]::NewGuid().ToString("N")

$Utf8 = New-Object System.Text.UTF8Encoding($false)

$Path = Join-Path (Get-Location).Path `
    "observability/prometheus/rules/temporary-delivery-test.yml"

$Compose = @(
    "-p", "euroflow-logistics-platform",
    "-f", "docker-compose.alerting.yml"
)

if (Test-Path $Path) {
    throw "Temporary verification rule already exists."
}

$Discovery = Invoke-RestMethod `
    "http://127.0.0.1:9090/api/v1/alertmanagers"

if (@(
    $Discovery.data.activeAlertmanagers |
        Where-Object { $_.url }
).Count -eq 0) {
    throw "No active Alertmanager endpoint."
}

function Reload-Prometheus {

    docker exec $Container /bin/promtool `
        check config /etc/prometheus/prometheus.yml

    if ($LASTEXITCODE -ne 0) {
        throw "Prometheus configuration validation failed."
    }

    docker kill --signal=HUP $Container

    if ($LASTEXITCODE -ne 0) {
        throw "Prometheus reload failed."
    }
}

function Wait-Notification {
    param(
        [string]$Status,
        [string]$VerificationId
    )

    $Timer = [Diagnostics.Stopwatch]::StartNew()

    for ($Attempt = 1; $Attempt -le 60; $Attempt++) {

        Start-Sleep -Seconds 2

        $Command = "import pathlib; p=pathlib.Path('/data/notifications.jsonl'); print(p.read_text() if p.exists() else '')"

        $Raw = docker compose @Compose exec -T `
            alert-receiver python -c $Command

        if ($LASTEXITCODE -ne 0) {
            throw "Notification evidence retrieval failed."
        }

        foreach ($Line in $Raw) {

            if ([string]::IsNullOrWhiteSpace($Line)) {
                continue
            }

            try {
                $Event = $Line | ConvertFrom-Json
            }
            catch {
                continue
            }

            if (
                $Event.notification.status -ne $Status -or
                $Event.notification.receiver -ne "euroflow-critical"
            ) {
                continue
            }

            foreach ($Alert in $Event.notification.alerts) {

                if (
                    $Alert.labels.verification_id -eq $VerificationId -and
                    $Alert.status -eq $Status -and
                    $Alert.labels.severity -eq "critical" -and
                    $Alert.labels.alertname -eq "EuroFlowNotificationDeliveryTest"
                ) {

                    $Timer.Stop()

                    return [pscustomobject]@{
                        Status = $Status
                        Receiver = $Event.notification.receiver
                        Alert = $Alert.labels.alertname
                        Severity = $Alert.labels.severity
                        ReceivedAt = $Event.receivedAt
                        VerificationId = $VerificationId
                        ObservedWaitSeconds = [Math]::Round(
                            $Timer.Elapsed.TotalSeconds, 2
                        )
                    }
                }
            }
        }
    }

    throw "Notification delivery timed out: $Status"
}

$Rule = @"
groups:
  - name: euroflow-delivery-verification
    interval: 5s
    rules:
      - alert: EuroFlowNotificationDeliveryTest
        expr: vector(1) == 1
        for: 5s
        labels:
          severity: critical
          verification_id: "$RunId"
        annotations:
          summary: "Synthetic notification delivery verification"
"@

try {
    [IO.File]::WriteAllText(
        $Path,
        $Rule,
        $Utf8
    )

    Reload-Prometheus

    $Firing = Wait-Notification `
        -Status "firing" `
        -VerificationId $RunId

    $Firing | Format-List

    Write-Host "PASS: Critical firing notification delivered" `
        -ForegroundColor Green

    $ResolvedRule = $Rule.Replace(
        "vector(1) == 1",
        "vector(0) == 1"
    )

    [IO.File]::WriteAllText(
        $Path,
        $ResolvedRule,
        $Utf8
    )

    Reload-Prometheus

    $Resolved = Wait-Notification `
        -Status "resolved" `
        -VerificationId $RunId

    $Resolved | Format-List

    Write-Host "PASS: Resolved notification delivered" `
        -ForegroundColor Green

    $ReportDirectory = Join-Path $env:LOCALAPPDATA `
        "EuroFlow\alerting-reports"

    New-Item -ItemType Directory -Force `
        -Path $ReportDirectory | Out-Null

    $Report = [ordered]@{
        verifiedAt = [DateTime]::UtcNow.ToString("o")
        verificationId = $RunId
        repositoryCommit = (git rev-parse HEAD).Trim()
        result = "PASS"
        firing = $Firing
        resolved = $Resolved
        scope = "Local synthetic critical alert delivery"
    }

    $ReportPath = Join-Path $ReportDirectory `
        "notification-delivery.json"

    [IO.File]::WriteAllText(
        $ReportPath,
        ($Report | ConvertTo-Json -Depth 8),
        $Utf8
    )

    Write-Host "`n=== EVIDENCE INTEGRITY ==="

    Get-FileHash $ReportPath -Algorithm SHA256

    Write-Host "`nEND-TO-END ALERT DELIVERY PASSED" `
        -ForegroundColor Green
}
finally {
    Remove-Item $Path -Force -ErrorAction SilentlyContinue

    Reload-Prometheus
}