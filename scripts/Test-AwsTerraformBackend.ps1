[CmdletBinding()]
param(
    [Parameter(Mandatory)]
    [string]$Bucket,

    [string]$Region = "eu-central-1"
)

$ErrorActionPreference = "Stop"

function Invoke-AwsJson {
    param([string[]]$Arguments)

    $Previous = $ErrorActionPreference

    try {
        $ErrorActionPreference = "Continue"

        $Output = aws @Arguments `
            --region $Region `
            --output json `
            --no-cli-pager 2>&1

        $Code = $LASTEXITCODE
    }
    finally {
        $ErrorActionPreference = $Previous
    }

    if ($Code -ne 0) {
        throw "AWS verification failed: $($Arguments -join ' ')"
    }

    return (($Output -join "`n") | ConvertFrom-Json)
}

$Identity = Invoke-AwsJson @(
    "sts", "get-caller-identity"
)

$Versioning = Invoke-AwsJson @(
    "s3api", "get-bucket-versioning",
    "--bucket", $Bucket
)

if ($Versioning.Status -ne "Enabled") {
    throw "State bucket versioning is not enabled."
}

Write-Host "PASS: State versioning enabled"

$Encryption = Invoke-AwsJson @(
    "s3api", "get-bucket-encryption",
    "--bucket", $Bucket
)

$Algorithms = @(
    $Encryption.ServerSideEncryptionConfiguration.Rules |
        ForEach-Object {
            $_.ApplyServerSideEncryptionByDefault.SSEAlgorithm
        }
)

if (
    $Algorithms.Count -eq 0 -or
    @(
        $Algorithms |
            Where-Object {
                $_ -notin @("AES256","aws:kms","aws:kms:dsse")
            }
    ).Count -gt 0
) {
    throw "Unsupported state encryption configuration."
}

Write-Host "PASS: State encryption enabled"

$PublicAccess = Invoke-AwsJson @(
    "s3api", "get-public-access-block",
    "--bucket", $Bucket
)

$Config = $PublicAccess.PublicAccessBlockConfiguration

foreach ($Property in @(
    "BlockPublicAcls",
    "IgnorePublicAcls",
    "BlockPublicPolicy",
    "RestrictPublicBuckets"
)) {
    if ($Config.$Property -ne $true) {
        throw "Public access protection missing: $Property"
    }
}

Write-Host "PASS: All four public access protections enabled"

$Ownership = Invoke-AwsJson @(
    "s3api", "get-bucket-ownership-controls",
    "--bucket", $Bucket
)

$Rules = @($Ownership.OwnershipControls.Rules)

if (
    $Rules.Count -ne 1 -or
    $Rules[0].ObjectOwnership -ne "BucketOwnerEnforced"
) {
    throw "Bucket owner enforcement missing."
}

Write-Host "PASS: Bucket owner enforcement enabled"

$PolicyStatus = Invoke-AwsJson @(
    "s3api", "get-bucket-policy-status",
    "--bucket", $Bucket
)

if ($PolicyStatus.PolicyStatus.IsPublic -ne $false) {
    throw "State bucket policy is public."
}

Write-Host "PASS: Bucket policy is not public"

$PolicyResponse = Invoke-AwsJson @(
    "s3api", "get-bucket-policy",
    "--bucket", $Bucket
)

$Policy = $PolicyResponse.Policy | ConvertFrom-Json

$TlsDenial = @(
    $Policy.Statement |
        Where-Object {
            $_.Effect -eq "Deny" -and
            $_.Principal -eq "*" -and
            @($_.Action) -contains "s3:*" -and
            @($_.Resource) -contains "arn:aws:s3:::$Bucket" -and
            @($_.Resource) -contains "arn:aws:s3:::$Bucket/*" -and
            "$($_.Condition.Bool.'aws:SecureTransport')" -eq "false"
        }
)

if ($TlsDenial.Count -eq 0) {
    throw "Explicit insecure transport denial missing."
}

Write-Host "PASS: Explicit insecure transport denial"

[pscustomobject]@{
    Timestamp = (Get-Date).ToUniversalTime().ToString("o")
    Result = "PASS"
    Versioning = "Enabled"
    Encryption = ($Algorithms -join ",")
    PublicAccessBlocked = $true
    BucketOwnerEnforced = $true
    PublicPolicy = $false
    InsecureTransportDenied = $true
}

Write-Host "AWS STATE BUCKET PROTECTION VERIFIED" `
    -ForegroundColor Green