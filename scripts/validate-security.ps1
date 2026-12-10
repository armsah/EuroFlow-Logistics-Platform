param(
    [switch]$Full,
    [switch]$DependencyCheck
)

$ErrorActionPreference = "Stop"

Push-Location (Join-Path $PSScriptRoot "..")

$temp = Join-Path ([System.IO.Path]::GetTempPath()) (
    "euroflow-security-" + [guid]::NewGuid().ToString("N")
)

$failures = [System.Collections.Generic.List[string]]::new()

function Invoke-SecurityGate {
    param(
        [string]$Name,
        [scriptblock]$Action
    )

    Write-Host "`nSECURITY GATE: $Name" -ForegroundColor Cyan

    & $Action

    if ($LASTEXITCODE -ne 0) {
        $failures.Add($Name)
        Write-Host "$Name FAILED" -ForegroundColor Red
    }
    else {
        Write-Host "$Name PASSED" -ForegroundColor Green
    }
}

try {
    $repository = (Get-Location).Path
    $reports = Join-Path $repository "security-reports"

    New-Item -ItemType Directory -Force `
        $temp, `
        $reports, `
        "$reports/gitleaks", `
        "$reports/npm", `
        "$reports/trivy", `
        "$reports/images", `
        "$reports/dependency-check" | Out-Null

    $files = @(git ls-files)

    if ($LASTEXITCODE -ne 0) {
        throw "Unable to enumerate tracked files."
    }

    foreach ($file in $files) {
        if (-not (Test-Path -LiteralPath $file -PathType Leaf)) {
            continue
        }

        $destination = Join-Path $temp $file

        New-Item -ItemType Directory -Force `
            ([System.IO.Path]::GetDirectoryName($destination)) | Out-Null

        Copy-Item -LiteralPath $file -Destination $destination
    }

    Copy-Item ".gitleaks.toml" (Join-Path $temp ".gitleaks.toml") -Force

    Invoke-SecurityGate "Gitleaks source snapshot" {
        docker run --rm `
            --mount "type=bind,source=$temp,target=/source,readonly" `
            --mount "type=bind,source=$reports,target=/reports" `
            zricethezav/gitleaks:v8.24.3 `
            dir /source `
            --config /source/.gitleaks.toml `
            --redact=100 `
            --report-format json `
            --report-path /reports/gitleaks/report.json `
            --exit-code 1
    }

    Invoke-SecurityGate "npm dependency audit" {
        Push-Location "frontend/euroflow-dashboard"

        try {
            npm audit --audit-level=high --json |
                Out-File "$reports/npm/audit.json" -Encoding utf8
        }
        finally {
            Pop-Location
        }
    }

    if ($Full) {
        foreach ($target in @(
            "terraform",
            "kubernetes",
            "helm"
        )) {
            Invoke-SecurityGate "Trivy $target configuration" {
                docker run --rm `
                    --mount "type=bind,source=$repository,target=/workspace,readonly" `
                    --mount "type=bind,source=$reports,target=/reports" `
                    --mount "type=volume,source=euroflow-trivy-cache,target=/root/.cache/trivy" `
                    aquasec/trivy:0.77.0 `
                    config `
                    --severity HIGH,CRITICAL `
                    --exit-code 1 `
                    --format json `
                    --output "/reports/trivy/$target.json" `
                    "/workspace/infra/$target"
            }
        }

        foreach ($component in @(
            "order-service",
            "inventory-service",
            "shipment-service",
            "dashboard"
        )) {
            $image = "euroflow/${component}:0.1.0"
            $archive = Join-Path $temp "$component.tar"

            docker image inspect $image | Out-Null

            if ($LASTEXITCODE -ne 0) {
                $failures.Add("Missing image $image")
                continue
            }

            docker image save --output $archive $image

            if ($LASTEXITCODE -ne 0) {
                $failures.Add("Image export $component")
                continue
            }

            Invoke-SecurityGate "Trivy image $component" {
                docker run --rm `
                    --mount "type=bind,source=$temp,target=/images,readonly" `
                    --mount "type=bind,source=$repository,target=/workspace,readonly" `
                    --mount "type=bind,source=$reports,target=/reports" `
                    --mount "type=volume,source=euroflow-trivy-cache,target=/root/.cache/trivy" `
                    aquasec/trivy:0.77.0 `
                    image `
                    --config /workspace/.trivy.yaml `
                    --ignorefile /workspace/.trivyignore `
                    --input "/images/$component.tar" `
                    --format json `
                    --output "/reports/images/$component.json"
            }

            Remove-Item $archive -Force
        }
    }
    else {
        Write-Host "Trivy scans not executed. Use -Full." `
            -ForegroundColor Yellow
    }

    if ($DependencyCheck) {
        if ([string]::IsNullOrWhiteSpace($env:NVD_API_KEY)) {
            throw "Set NVD_API_KEY securely before Dependency-Check."
        }

        Invoke-SecurityGate "OWASP Dependency-Check" {
            mvn -B -ntp `
                -f backend/pom.xml `
                "-DskipTests" `
                package `
                org.owasp:dependency-check-maven:12.1.8:aggregate `
                "-DfailBuildOnCVSS=7" `
                "-DfailOnError=true" `
                "-Dformat=ALL" `
                "-DnvdApiKeyEnvironmentVariable=NVD_API_KEY" `
                "-DdataDirectory=$repository/.dependency-check-data" `
                "-DoutputDirectory=$reports/dependency-check" `
                "-DsuppressionFile=$repository/security/dependency-check-suppressions.xml" `
                "-DretireJsAnalyzerEnabled=false" `
                "-DnodeAuditAnalyzerEnabled=false" `
                "-DnodeAnalyzerEnabled=false" `
                "-DassemblyAnalyzerEnabled=false"
        }
    }
    else {
        Write-Host "OWASP scan not executed. Use -DependencyCheck." `
            -ForegroundColor Yellow
    }

    if ($failures.Count -gt 0) {
        Write-Host "`nFAILED SECURITY GATES:" -ForegroundColor Red

        foreach ($failure in $failures) {
            Write-Host " - $failure" -ForegroundColor Red
        }

        throw "$($failures.Count) security gates failed."
    }

    if ($Full -and $DependencyCheck) {
        Write-Host "EUROFLOW FULL SECURITY VALIDATION PASSED" `
            -ForegroundColor Green
    }
    else {
        Write-Host "EUROFLOW SELECTED SECURITY GATES PASSED" `
            -ForegroundColor Green
    }
}
finally {
    Remove-Item $temp -Recurse -Force -ErrorAction SilentlyContinue
    Pop-Location
}
