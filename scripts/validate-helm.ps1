$ErrorActionPreference = "Stop"

Push-Location (Join-Path $PSScriptRoot "..")

$temp = Join-Path ([System.IO.Path]::GetTempPath()) (
    "euroflow-helm-" + [guid]::NewGuid().ToString("N")
)

New-Item -ItemType Directory -Path $temp | Out-Null

try {
    $chart = "infra/helm/euroflow"

    $environments = @(
        @{ Name = "local"; Count = 14; Autoscaling = $false },
        @{ Name = "azure"; Count = 22; Autoscaling = $true },
        @{ Name = "aws"; Count = 22; Autoscaling = $true }
    )

    foreach ($environment in $environments) {
        $name = $environment.Name
        $values = "$chart/values-$name.yaml"

        helm lint $chart --strict -f $values

        if ($LASTEXITCODE -ne 0) {
            throw "Helm lint failed: $name"
        }

        $rendered = helm template euroflow $chart `
            --namespace euroflow `
            --kube-version 1.34.0 `
            -f $values

        if ($LASTEXITCODE -ne 0) {
            throw "Helm rendering failed: $name"
        }

        $text = $rendered -join "`n"
        $filename = "$name.yaml"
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

        if ($count -ne $environment.Count) {
            throw "$name resource count invalid: $count"
        }

        $expected = @{
            Deployment = 4
            Service = 4
            ConfigMap = 2
            ServiceAccount = 1
            ResourceQuota = 1
            LimitRange = 1
            Pod = 1
            HorizontalPodAutoscaler = 0
            PodDisruptionBudget = 0
        }

        if ($environment.Autoscaling) {
            $expected.HorizontalPodAutoscaler = 4
            $expected.PodDisruptionBudget = 4
        }

        foreach ($kind in $expected.Keys) {
            $actual = [regex]::Matches(
                $text,
                "(?m)^kind: $kind$"
            ).Count

            if ($actual -ne $expected[$kind]) {
                throw "$name invalid $kind count: $actual"
            }
        }

        foreach ($control in @(
            "runAsNonRoot: true",
            "readOnlyRootFilesystem: true",
            "allowPrivilegeEscalation: false",
            "startupProbe:",
            "readinessProbe:",
            "livenessProbe:",
            "automountServiceAccountToken: false",
            "checksum/config:"
        )) {
            if ($text -notmatch [regex]::Escape($control)) {
                throw "Required control missing: $control"
            }
        }

        if ($text -match '(?m)^kind: Secret$') {
            throw "Generated Secret manifests prohibited."
        }

        if ($name -eq "azure" -and $text -notmatch 'azurecr\.io/euroflow/') {
            throw "Azure registry configuration missing."
        }

        if ($name -eq "aws" -and $text -notmatch 'amazonaws\.com/euroflow/') {
            throw "AWS registry configuration missing."
        }

        docker run --rm `
            --mount "type=bind,source=$temp,target=/manifests,readonly" `
            ghcr.io/yannh/kubeconform:v0.7.0 `
            -strict `
            -summary `
            -kubernetes-version 1.34.0 `
            "/manifests/$filename"

        if ($LASTEXITCODE -ne 0) {
            throw "Schema validation failed: $name"
        }

        Write-Host "$name HELM VALIDATION PASSED ($count resources)" `
            -ForegroundColor Green
    }

    $invalidCases = @(
        @{
            Name = "Invalid image pull policy"
            Arguments = @("--set", "global.imagePullPolicy=Invalid")
        },
        @{
            Name = "Invalid replica count"
            Arguments = @("--set", "applications.order-service.replicas=0")
        },
        @{
            Name = "Invalid autoscaling bounds"
            Arguments = @(
                "--set", "autoscaling.enabled=true",
                "--set", "autoscaling.minReplicas=4",
                "--set", "autoscaling.maxReplicas=2"
            )
        },
        @{
            Name = "Empty existing Secret"
            Arguments = @("--set-string", "existingSecret=")
        },
        @{
            Name = "Invalid disruption budget"
            Arguments = @(
                "--set", "podDisruptionBudget.enabled=true",
                "--set", "podDisruptionBudget.maxUnavailable=1"
            )
        }
    )

    foreach ($case in $invalidCases) {
        $arguments = $case.Arguments

        $previous = $ErrorActionPreference

        try {
            $ErrorActionPreference = "Continue"

            $result = helm template euroflow $chart @arguments 2>&1
            $exitCode = $LASTEXITCODE
        }
        finally {
            $ErrorActionPreference = $previous
        }

        if ($exitCode -eq 0) {
            throw "Invalid configuration accepted: $($case.Name)"
        }

        Write-Host "$($case.Name) REJECTED" -ForegroundColor Green
    }

    helm package $chart --destination $temp

    if ($LASTEXITCODE -ne 0) {
        throw "Helm packaging failed."
    }

    $package = Join-Path $temp "euroflow-0.1.0.tgz"

    if (-not (Test-Path $package)) {
        throw "Chart package missing."
    }

    helm show chart $package

    if ($LASTEXITCODE -ne 0) {
        throw "Packaged chart inspection failed."
    }

    helm lint $package --strict

    if ($LASTEXITCODE -ne 0) {
        throw "Packaged chart lint failed."
    }

    Write-Host "HELM CHART PACKAGING PASSED" -ForegroundColor Green
    Write-Host "EUROFLOW HELM VALIDATION PASSED" -ForegroundColor Green
}
finally {
    Remove-Item $temp -Recurse -Force
    Pop-Location
}
