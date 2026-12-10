$ErrorActionPreference = "Stop"

Push-Location (Join-Path $PSScriptRoot "..")

try {
    $compose = @(
        "-f", "docker-compose.yml",
        "-f", "docker-compose.override.yml",
        "-f", "docker-compose.observability.yml"
    )

    docker compose @compose stop tempo

    if ($LASTEXITCODE -ne 0) {
        throw "Unable to stop Tempo."
    }

    docker compose @compose create tempo

    if ($LASTEXITCODE -ne 0) {
        throw "Unable to create Tempo."
    }

    $id = docker compose @compose ps -a -q tempo

    if (-not $id) {
        throw "Tempo container not found."
    }

    $metadata = (docker inspect $id | ConvertFrom-Json)[0]

    $volume = (
        $metadata.Mounts |
            Where-Object {
                $_.Destination -eq "/var/tempo" -and
                $_.Type -eq "volume"
            }
    ).Name

    if (-not $volume) {
        throw "Tempo storage volume not found."
    }

    docker run --rm --user 0:0 `
        --mount "type=volume,source=$volume,target=/var/tempo" `
        alpine:3.22 sh -ec `
        'mkdir -p /var/tempo/blocks /var/tempo/wal && chown -R 10001:10001 /var/tempo && chmod 750 /var/tempo /var/tempo/blocks /var/tempo/wal'

    if ($LASTEXITCODE -ne 0) {
        throw "Tempo storage initialization failed."
    }

    docker run --rm --user 10001:10001 `
        --cap-drop ALL `
        --security-opt no-new-privileges:true `
        --mount "type=volume,source=$volume,target=/var/tempo" `
        alpine:3.22 sh -ec `
        'test -w /var/tempo/blocks && test -w /var/tempo/wal'

    if ($LASTEXITCODE -ne 0) {
        throw "Tempo storage permission validation failed."
    }

    Write-Host "TEMPO STORAGE INITIALIZED" -ForegroundColor Green
}
finally {
    Pop-Location
}
