[CmdletBinding()]
param(
    [Parameter(Mandatory)]
    [string]$BackendConfigFile,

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
$backendConfig = (Resolve-Path $BackendConfigFile).Path

$backendText = Get-Content $backendConfig -Raw

if ($backendText -notmatch '(?m)^\s*encrypt\s*=\s*true\s*$') {
    throw "Terraform state encryption must be enabled."
}

if ($backendText -notmatch '(?m)^\s*use_lockfile\s*=\s*true\s*$') {
    throw "Terraform state locking must be enabled."
}
$plan = Join-Path $terraform "deployment.tfplan"

foreach ($command in @("aws", "terraform")) {
    Get-Command $command -ErrorAction Stop | Out-Null
}

aws sts get-caller-identity --output json
Assert-NativeSuccess "AWS authentication"

terraform "-chdir=$terraform" init `
    "-backend-config=$backendConfig" `
    -input=false `
    -lockfile=readonly

Assert-NativeSuccess "Protected Terraform backend initialization"
Assert-NativeSuccess "Terraform initialization"

terraform "-chdir=$terraform" validate
Assert-NativeSuccess "Terraform validation"

terraform "-chdir=$terraform" plan -lock-timeout=300s `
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

terraform "-chdir=$terraform" apply -lock-timeout=300s -input=false $plan
Assert-NativeSuccess "AWS infrastructure deployment"

terraform "-chdir=$terraform" output
Assert-NativeSuccess "AWS deployment outputs"

Write-Host "AWS INFRASTRUCTURE PROVISIONED"
Write-Host "Complete application deployment using docs/AWS-DEPLOYMENT-GUIDE.md."
