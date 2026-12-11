[CmdletBinding()]
param(
    [Parameter(Mandatory)]
    [string]$VariablesFile,

    [switch]$Apply
)

Set-StrictMode -Version Latest
$ErrorActionPreference = "Stop"

function Assert-NativeSuccess {
    param([string]$Operation)

    if ($LASTEXITCODE -ne 0) {
        throw "$Operation failed: $LASTEXITCODE"
    }
}

$root = Split-Path $PSScriptRoot -Parent
$terraform = Join-Path $root "infra/terraform/aws"
$variables = (Resolve-Path $VariablesFile).Path
$plan = Join-Path $terraform "deployment.tfplan"

foreach ($command in @("aws", "terraform")) {
    Get-Command $command -ErrorAction Stop | Out-Null
}

aws sts get-caller-identity --output json
Assert-NativeSuccess "AWS authentication"

terraform "-chdir=$terraform" init -input=false -lockfile=readonly
Assert-NativeSuccess "Terraform initialization"

terraform "-chdir=$terraform" validate
Assert-NativeSuccess "Terraform validation"

terraform "-chdir=$terraform" plan `
    "-var-file=$variables" `
    "-out=$plan" `
    -input=false

Assert-NativeSuccess "AWS deployment planning"

if (-not $Apply) {
    Write-Host "PLAN CREATED. NO RESOURCES PROVISIONED."
    return
}

$confirmation = Read-Host "AWS resources incur charges. Type DEPLOY-AWS"

if ($confirmation -cne "DEPLOY-AWS") {
    throw "Deployment cancelled."
}

terraform "-chdir=$terraform" apply -input=false $plan
Assert-NativeSuccess "AWS infrastructure deployment"

terraform "-chdir=$terraform" output
Assert-NativeSuccess "AWS deployment outputs"

Write-Host "AWS INFRASTRUCTURE PROVISIONED"
Write-Host "Complete application deployment using docs/AWS-DEPLOYMENT-GUIDE.md."
