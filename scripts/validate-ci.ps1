$ErrorActionPreference = "Stop"

Push-Location (Join-Path $PSScriptRoot "..")

try {
    $repository = (Get-Location).Path

    docker run --rm `
        --mount "type=bind,source=$repository,target=/workspace,readonly" `
        --workdir /workspace `
        python:3.13-alpine `
        sh -ec "pip install --quiet --disable-pip-version-check PyYAML==6.0.2 && python scripts/ci/validate-pipeline.py"

    if ($LASTEXITCODE -ne 0) {
        throw "GitLab pipeline structural validation failed."
    }

    git check-ignore -q -- .env

    if ($LASTEXITCODE -ne 0) {
        throw ".env must remain ignored."
    }

    if (git ls-files -- .env) {
        throw ".env must not be tracked."
    }

    Write-Host "CI CREDENTIAL PROTECTION PASSED" -ForegroundColor Green
    Write-Host "EUROFLOW CI VALIDATION PASSED" -ForegroundColor Green
}
finally {
    Pop-Location
}
