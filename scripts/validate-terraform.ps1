$ErrorActionPreference = "Stop"

Push-Location (Join-Path $PSScriptRoot "..")

try {
    terraform version

    if ($LASTEXITCODE -ne 0) {
        throw "Terraform unavailable."
    }

    foreach ($cloud in @("azure", "aws")) {
        $directory = "infra/terraform/$cloud"

        Write-Host "VALIDATING $cloud INFRASTRUCTURE" `
            -ForegroundColor Cyan

        terraform "-chdir=$directory" fmt -check -recursive

        if ($LASTEXITCODE -ne 0) {
            throw "$cloud formatting validation failed."
        }

        terraform "-chdir=$directory" init `
            -backend=false `
            -input=false `
            -no-color

        if ($LASTEXITCODE -ne 0) {
            throw "$cloud provider initialization failed."
        }

        terraform "-chdir=$directory" validate -no-color

        if ($LASTEXITCODE -ne 0) {
            throw "$cloud Terraform validation failed."
        }

        $result = terraform "-chdir=$directory" validate -json

        if ($LASTEXITCODE -ne 0) {
            throw "$cloud JSON validation failed."
        }

        $validation = ($result -join "`n") | ConvertFrom-Json

        if (-not $validation.valid -or $validation.error_count -ne 0) {
            throw "$cloud contains invalid configuration."
        }

        if (-not (Test-Path "$directory/.terraform.lock.hcl")) {
            throw "$cloud provider lock file missing."
        }

        $resources = @(
            Get-ChildItem $directory -Filter "*.tf" |
                Select-String '^\s*resource\s+"'
        )

        Write-Host "$cloud RESOURCE DECLARATIONS: $($resources.Count)"
        Write-Host "$cloud TERRAFORM VALIDATION PASSED" `
            -ForegroundColor Green
    }

    foreach ($path in @(
        "infra/terraform/azure/terraform.tfvars",
        "infra/terraform/aws/terraform.tfvars",
        "infra/terraform/azure/terraform.tfstate",
        "infra/terraform/aws/terraform.tfstate",
        "infra/terraform/azure/.terraform/providers",
        "infra/terraform/aws/.terraform/providers"
    )) {
        git check-ignore -q -- $path

        if ($LASTEXITCODE -ne 0) {
            throw "Sensitive or generated path not ignored: $path"
        }
    }

    foreach ($cloud in @("azure", "aws")) {
        git check-ignore -q -- "infra/terraform/$cloud/terraform.example.tfvars"

        if ($LASTEXITCODE -eq 0) {
            throw "$cloud example configuration must not be ignored."
        }

        git check-ignore -q -- "infra/terraform/$cloud/.terraform.lock.hcl"

        if ($LASTEXITCODE -eq 0) {
            throw "$cloud provider lock file must not be ignored."
        }
    }

    Write-Host "TERRAFORM STATE AND CREDENTIAL PROTECTION PASSED" `
        -ForegroundColor Green

    Write-Host "EUROFLOW TERRAFORM VALIDATION PASSED" `
        -ForegroundColor Green
}
finally {
    Pop-Location
}
