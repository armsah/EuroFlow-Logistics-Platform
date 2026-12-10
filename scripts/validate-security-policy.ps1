$ErrorActionPreference = "Stop"

Push-Location (Join-Path $PSScriptRoot "..")

try {
    $repository = (Get-Location).Path

    docker run --rm `
        --mount "type=bind,source=$repository,target=/workspace,readonly" `
        --workdir /workspace `
        python:3.13-alpine `
        sh -ec "pip install --quiet --disable-pip-version-check --root-user-action=ignore PyYAML==6.0.2 && python scripts/ci/validate-security-policy.py"

    if ($LASTEXITCODE -ne 0) {
        throw "Security policy validation failed."
    }

    foreach ($path in @(
        ".env",
        "security-reports/gitleaks/report.json",
        ".trivy-cache/database",
        ".dependency-check-data/database"
    )) {
        git check-ignore -q -- $path

        if ($LASTEXITCODE -ne 0) {
            throw "Sensitive or generated path not ignored: $path"
        }
    }

    Write-Host "SECURITY REPORT AND CACHE PROTECTION PASSED" `
        -ForegroundColor Green
}
finally {
    Pop-Location
}
