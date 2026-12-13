param(
    [ValidateRange(1,1440)]
    [int]$DurationMinutes = 15,

    [ValidateRange(1,60)]
    [int]$IntervalSeconds = 2,

    [string]$BaseUrl = "http://localhost:4200",

    [double]$MinimumAvailability = 99.9,

    [double]$MaximumP95Ms = 500,

    [double]$MaximumP99Ms = 1000
)

$ErrorActionPreference = "Stop"

$SecureToken = Read-Host `
    "Paste a fresh dashboard API access token" `
    -AsSecureString

$Pointer = [Runtime.InteropServices.Marshal]::SecureStringToBSTR(
    $SecureToken
)

try {
    $Token = [Runtime.InteropServices.Marshal]::PtrToStringBSTR(
        $Pointer
    )
}
finally {
    [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($Pointer)
}

$Headers = @{
    Authorization = "Bearer $Token"
}

$Endpoints = @(
    "/api/v1/orders",
    "/api/v1/inventory",
    "/api/v1/shipments"
)

$Samples = New-Object `
    'System.Collections.Generic.List[object]'

$Start = [DateTime]::UtcNow
$Deadline = $Start.AddMinutes($DurationMinutes)

function Get-Percentile {
    param(
        [double[]]$Values,
        [double]$Percentile
    )

    if ($Values.Count -eq 0) {
        return $null
    }

    $Sorted = @($Values | Sort-Object)

    $Index = [math]::Max(
        0,
        [math]::Ceiling(
            $Percentile * $Sorted.Count
        ) - 1
    )

    return [math]::Round($Sorted[$Index],2)
}

try {
    foreach ($Endpoint in $Endpoints) {

        $Response = Invoke-WebRequest `
            -Uri ($BaseUrl + $Endpoint) `
            -Headers $Headers `
            -UseBasicParsing `
            -TimeoutSec 10

        if ($Response.StatusCode -ne 200) {
            throw "Authenticated preflight failed."
        }

        Write-Host "PASS: $Endpoint authenticated preflight"
    }

    Write-Host "Reliability observation started."

    while ([DateTime]::UtcNow -lt $Deadline) {

        foreach ($Endpoint in $Endpoints) {

            $Timer = [Diagnostics.Stopwatch]::StartNew()
            $Success = $false
            $Status = 0

            try {
                $Response = Invoke-WebRequest `
                    -Uri ($BaseUrl + $Endpoint) `
                    -Headers $Headers `
                    -UseBasicParsing `
                    -TimeoutSec 10

                $Status = [int]$Response.StatusCode
                $Success = ($Status -eq 200)
            }
            catch {
                if ($_.Exception.Response) {
                    $Status = [int]$_.Exception.Response.StatusCode
                }
            }

            $Timer.Stop()

            $Samples.Add(
                [pscustomobject]@{
                    Timestamp = [DateTime]::UtcNow.ToString("o")
                    Endpoint = $Endpoint
                    Success = $Success
                    Status = $Status
                    LatencyMs = [math]::Round(
                        $Timer.Elapsed.TotalMilliseconds,2
                    )
                }
            )

            if ($Status -in @(401,403)) {
                throw "Authentication expired or rejected."
            }
        }

        if ($Samples.Count % 90 -eq 0) {

            $Failures = @(
                $Samples |
                    Where-Object { -not $_.Success }
            ).Count

            Write-Host "Requests: $($Samples.Count); failures: $Failures"
        }

        Start-Sleep -Seconds $IntervalSeconds
    }

    $Results = @()

    foreach ($Endpoint in $Endpoints) {

        $Data = @(
            $Samples |
                Where-Object {
                    $_.Endpoint -eq $Endpoint
                }
        )

        if ($Data.Count -eq 0) {
            throw "No observations for $Endpoint"
        }

        $Successful = @(
            $Data |
                Where-Object { $_.Success }
        )

        $Availability = 100.0 *
            $Successful.Count / $Data.Count

        $Latencies = @(
            $Successful |
                ForEach-Object { $_.LatencyMs }
        )

        $P95 = Get-Percentile $Latencies 0.95
        $P99 = Get-Percentile $Latencies 0.99

        $Passed = (
            $Availability -ge $MinimumAvailability -and
            $null -ne $P95 -and
            $null -ne $P99 -and
            $P95 -le $MaximumP95Ms -and
            $P99 -le $MaximumP99Ms
        )

        $Results += [pscustomobject]@{
            Endpoint = $Endpoint
            Requests = $Data.Count
            Successful = $Successful.Count
            Failed = $Data.Count - $Successful.Count
            AvailabilityPercent = [math]::Round(
                $Availability,4
            )
            P95Ms = $P95
            P99Ms = $P99
            Result = $(if ($Passed) {"PASS"} else {"FAIL"})
        }
    }

    $Failures = @(
        $Results |
            Where-Object { $_.Result -ne "PASS" }
    )

    $Report = [ordered]@{
        StartedUtc = $Start.ToString("o")
        FinishedUtc = [DateTime]::UtcNow.ToString("o")
        DurationMinutes = $DurationMinutes
        Commit = (git rev-parse HEAD).Trim()
        Requests = $Samples.Count
        MinimumAvailability = $MinimumAvailability
        MaximumP95Ms = $MaximumP95Ms
        MaximumP99Ms = $MaximumP99Ms
        Endpoints = $Results
        Result = $(if ($Failures.Count -eq 0) {
            "PASS"
        } else {
            "FAIL"
        })
    }

    $Directory = Join-Path $env:LOCALAPPDATA `
        "EuroFlow\reliability-reports"

    New-Item -ItemType Directory `
        -Path $Directory -Force | Out-Null

    $Report | ConvertTo-Json -Depth 10 |
        Set-Content `
            (Join-Path $Directory "extended-reliability.json") `
            -Encoding UTF8

    $Samples | Export-Csv `
        (Join-Path $Directory "extended-reliability-samples.csv") `
        -NoTypeInformation

    $Results | Format-Table -AutoSize

    if ($Failures.Count -gt 0) {
        throw "One or more reliability objectives failed."
    }

    Write-Host "EXTENDED RELIABILITY VERIFICATION PASSED" `
        -ForegroundColor Green
}
finally {
    $Headers.Clear()

    Remove-Variable Token,SecureToken `
        -ErrorAction SilentlyContinue
}