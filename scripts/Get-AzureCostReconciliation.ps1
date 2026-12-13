param(
    [int]$MaxAttempts = 5
)

$ErrorActionPreference = "Stop"

$Root = Join-Path $env:LOCALAPPDATA "EuroFlow"

$Config = Get-Content (
    Join-Path $Root "azure-recovery-configuration.json"
) -Raw | ConvertFrom-Json

$Body = @{
    type = "ActualCost"
    timeframe = "MonthToDate"
    dataset = @{
        granularity = "None"
        aggregation = @{
            totalCost = @{
                name = "PreTaxCost"
                function = "Sum"
            }
        }
        filter = @{
            dimensions = @{
                name = "ResourceGroup"
                operator = "In"
                values = @($Config.ResourceGroup)
            }
        }
        grouping = @(
            @{
                type = "Dimension"
                name = "ResourceGroup"
            }
        )
    }
}

$File = Join-Path $Root "cost-query.json"

[IO.File]::WriteAllText(
    $File,
    ($Body | ConvertTo-Json -Depth 15),
    (New-Object System.Text.UTF8Encoding($false))
)

$Uri = "https://management.azure.com/subscriptions/$($Config.Subscription)/providers/Microsoft.CostManagement/query?api-version=2023-11-01"

$Rows = @()

do {
    $Success = $false

    for ($Attempt = 1; $Attempt -le $MaxAttempts; $Attempt++) {
        $Previous = $ErrorActionPreference

        try {
            $ErrorActionPreference = "Continue"

            $Raw = az rest --method post `
                --url $Uri `
                --body "@$File" `
                --headers "Content-Type=application/json" `
                -o json 2>&1

            $Code = $LASTEXITCODE
        }
        finally {
            $ErrorActionPreference = $Previous
        }

        if ($Code -eq 0) {
            $Success = $true
            break
        }

        if (($Raw -join "`n") -notmatch '429|Too Many Requests') {
            throw "Azure Cost Management query failed."
        }

        if ($Attempt -lt $MaxAttempts) {
            $Delay = [int](30 * [Math]::Pow(2,$Attempt-1))
            Write-Host "Billing API rate limited; retrying in $Delay seconds."
            Start-Sleep -Seconds $Delay
        }
    }

    if (-not $Success) {
        throw "Billing API remains rate limited. Actual costs unverified."
    }

    $Response = ($Raw -join "`n") | ConvertFrom-Json
    $Columns = @($Response.properties.columns.name)

    foreach ($Row in $Response.properties.rows) {
        $Entry = [ordered]@{}

        for ($i = 0; $i -lt $Columns.Count; $i++) {
            $Entry[$Columns[$i]] = $Row[$i]
        }

        $Rows += [pscustomobject]$Entry
    }

    $Uri = $Response.properties.nextLink
}
while ($Uri)

$Rows | Format-Table -AutoSize

$Report = @{
    VerifiedAt = [DateTime]::UtcNow.ToString("o")
    ResourceGroup = $Config.ResourceGroup
    Period = "MonthToDate"
    CostType = "ActualCost"
    EuroFlowCosts = $Rows
    BillingFinalized = $false
    Result = "QUERY_SUCCESS"
}

$Report | ConvertTo-Json -Depth 15 |
    Set-Content (
        Join-Path $Root "milestone-reports\azure-billing-verification.json"
    )

if ($Rows.Count -eq 0) {
    Write-Warning "No posted cost records. Zero expenditure is not established."
}

Write-Host "BILLING QUERY COMPLETED"