[CmdletBinding()]
param(
    [Parameter(Mandatory)]
    [string]$Region,

    [Parameter(Mandatory)]
    [ValidatePattern('^[a-zA-Z0-9_][a-zA-Z0-9_.-]{0,127}$')]
    [string]$ImageTag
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

$registry = terraform "-chdir=$terraform" output -raw container_registry
Assert-NativeSuccess "ECR registry lookup"

$json = terraform "-chdir=$terraform" output -json ecr_repository_urls
Assert-NativeSuccess "ECR repository lookup"

$repositories = $json | ConvertFrom-Json

$components = @(
    "order-service",
    "inventory-service",
    "shipment-service",
    "dashboard"
)

$registryPassword = aws ecr get-login-password --region $Region
Assert-NativeSuccess "ECR authentication"

try {
    $registryPassword |
        docker login $registry --username AWS --password-stdin

    Assert-NativeSuccess "Docker ECR login"

    Remove-Variable registryPassword -ErrorAction SilentlyContinue

    Push-Location $root

    try {
        foreach ($component in $components) {

            if ($component -eq "dashboard") {
                $context = "frontend/euroflow-dashboard"
                $dockerfile = "$context/Dockerfile"
            } else {
                $context = "backend"
                $dockerfile = "backend/$component/Dockerfile"
            }

            $repository = $repositories.PSObject.Properties[$component].Value
            $image = "${repository}:${ImageTag}"

            docker build --pull `
                --platform linux/amd64 `
                --file $dockerfile `
                --tag $image `
                $context

            Assert-NativeSuccess "Build $component"

            docker push $image
            Assert-NativeSuccess "Publish $component"
        }
    }
    finally {
        Pop-Location
    }
}
finally {
    Remove-Variable registryPassword -ErrorAction SilentlyContinue
    docker logout $registry
}

Write-Host "ALL FOUR APPLICATION IMAGES PUBLISHED TO ECR"
