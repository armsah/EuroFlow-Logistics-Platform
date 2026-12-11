[CmdletBinding()]
param(
    [Parameter(Mandatory)]
    [string]$VariablesFile,

    [switch]$Destroy,

    [switch]$DisposableDatabase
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
$plan = Join-Path $terraform "destruction.tfplan"

aws sts get-caller-identity --output json
Assert-NativeSuccess "AWS authentication"

terraform "-chdir=$terraform" state list
Assert-NativeSuccess "Terraform state inspection"

if ($DisposableDatabase) {
    if (-not $Destroy) {
        throw "Disposable database changes require -Destroy."
    }

    $confirmation = Read-Host "Permanent database loss possible. Type DELETE-DATABASE"

    if ($confirmation -cne "DELETE-DATABASE") {
        throw "Database deletion cancelled."
    }

    terraform "-chdir=$terraform" apply `
        "-var-file=$variables" `
        "-var=postgres_deletion_protection=false" `
        "-var=postgres_skip_final_snapshot=true" `
        "-target=aws_db_instance.main"

    Assert-NativeSuccess "Disable disposable database protection"
}

$arguments = @(
    "-chdir=$terraform",
    "plan",
    "-destroy",
    "-var-file=$variables",
    "-out=$plan",
    "-input=false"
)

if ($DisposableDatabase) {
    $arguments += "-var=postgres_deletion_protection=false"
    $arguments += "-var=postgres_skip_final_snapshot=true"
}

terraform @arguments
Assert-NativeSuccess "AWS destruction planning"

if (-not $Destroy) {
    Write-Host "DESTRUCTION PLAN CREATED. NO RESOURCES DELETED."
    return
}

$confirmation = Read-Host "Review the plan. Type DESTROY-AWS"

if ($confirmation -cne "DESTROY-AWS") {
    throw "Destruction cancelled."
}

terraform "-chdir=$terraform" apply -input=false $plan
Assert-NativeSuccess "AWS infrastructure destruction"

$remaining = @(terraform "-chdir=$terraform" state list)
Assert-NativeSuccess "Final state inspection"

if ($remaining.Count -gt 0) {
    $remaining
    throw "Terraform state still contains resources."
}

Write-Host "TERRAFORM-MANAGED AWS RESOURCES DESTROYED"
Write-Host "Check EBS volumes, snapshots, ECR, CloudWatch and AWS billing separately."
