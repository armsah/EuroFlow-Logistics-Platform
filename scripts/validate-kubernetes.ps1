$ErrorActionPreference = "Stop"

Push-Location (Join-Path $PSScriptRoot "..")

$temp = Join-Path ([System.IO.Path]::GetTempPath()) (
    "euroflow-kubernetes-" + [guid]::NewGuid().ToString("N")
)

New-Item -ItemType Directory -Path $temp | Out-Null

try {
    $overlays = @(
        @{
            Name = "base"
            Path = "infra/kubernetes/base"
            Count = 14
        },
        @{
            Name = "scalable"
            Path = "infra/kubernetes/overlays/scalable"
            Count = 22
        }
    )

    foreach ($overlay in $overlays) {
        $rendered = kubectl kustomize $overlay.Path

        if ($LASTEXITCODE -ne 0) {
            throw "Kustomize rendering failed: $($overlay.Name)"
        }

        $text = $rendered -join "`n"
        $filename = "$($overlay.Name).yaml"
        $output = Join-Path $temp $filename

        [System.IO.File]::WriteAllText(
            $output,
            $text + "`n",
            [System.Text.UTF8Encoding]::new($false)
        )

        $count = [regex]::Matches(
            $text,
            '(?m)^kind:\s+\S+'
        ).Count

        if ($count -ne $overlay.Count) {
            throw "Unexpected resource count: $count"
        }

        $deploymentCount = [regex]::Matches(
            $text,
            '(?m)^kind: Deployment$'
        ).Count

        if ($deploymentCount -ne 4) {
            throw "Expected four Deployments."
        }

        foreach ($required in @(
            "runAsNonRoot: true",
            "readOnlyRootFilesystem: true",
            "allowPrivilegeEscalation: false",
            "automountServiceAccountToken: false",
            "startupProbe:",
            "readinessProbe:",
            "livenessProbe:",
            "requests:",
            "limits:"
        )) {
            if ($text -notmatch [regex]::Escape($required)) {
                throw "Required deployment control missing: $required"
            }
        }

        if ($text -match '(?m)^kind: Secret$') {
            throw "Static Secret manifest prohibited."
        }

        docker run --rm `
            --mount "type=bind,source=$temp,target=/manifests,readonly" `
            ghcr.io/yannh/kubeconform:v0.7.0 `
            -strict `
            -summary `
            -kubernetes-version 1.34.0 `
            "/manifests/$filename"

        if ($LASTEXITCODE -ne 0) {
            throw "Kubernetes schema validation failed."
        }

        Write-Host "$($overlay.Name): $count RESOURCES VERIFIED" `
            -ForegroundColor Green
    }

    Write-Host "EUROFLOW KUBERNETES VALIDATION PASSED" `
        -ForegroundColor Green
}
finally {
    Remove-Item $temp -Recurse -Force
    Pop-Location
}
