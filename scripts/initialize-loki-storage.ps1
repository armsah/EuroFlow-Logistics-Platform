$ErrorActionPreference = "Stop"

Push-Location (Join-Path $PSScriptRoot "..")

try {
    $compose = @(
        "-f", "docker-compose.yml",
        "-f", "docker-compose.override.yml",
        "-f", "docker-compose.observability.yml",
        "-f", "docker-compose.monitoring.yml",
        "-f", "docker-compose.logging.yml"
    )

    docker compose @compose stop loki

    if ($LASTEXITCODE -ne 0) {
        throw "Cannot stop Loki."
    }

    docker compose @compose create loki

    if ($LASTEXITCODE -ne 0) {
        throw "Cannot create Loki container."
    }

    $id = docker compose @compose ps -aq loki

    $metadata = (docker inspect $id | ConvertFrom-Json)[0]

    $mount = $metadata.Mounts |
        Where-Object { $_.Destination -eq "/loki" } |
        Select-Object -First 1

    if (-not $mount -or $mount.Type -ne "volume") {
        throw "Loki persistent volume missing."
    }

    docker run --rm `
        --user "0:0" `
        --mount "type=volume,source=$($mount.Name),target=/loki" `
        alpine:3.22 `
        sh -ec "mkdir -p /loki/chunks /loki/rules /loki/index /loki/index-cache /loki/compactor /loki/wal && chown -R 10001:10001 /loki && chmod 750 /loki"

    if ($LASTEXITCODE -ne 0) {
        throw "Loki storage initialization failed."
    }

    docker run --rm `
        --user "10001:10001" `
        --cap-drop ALL `
        --mount "type=volume,source=$($mount.Name),target=/loki" `
        alpine:3.22 `
        sh -ec "test -w /loki && test -w /loki/chunks && test -w /loki/index"

    if ($LASTEXITCODE -ne 0) {
        throw "Loki storage permission verification failed."
    }

    Write-Host "LOKI STORAGE INITIALIZED" `
        -ForegroundColor Green
}
finally {
    Pop-Location
}
