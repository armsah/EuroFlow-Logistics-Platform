param(
    [Parameter(Mandatory)]
    [string]$VaultName,

    [Parameter(Mandatory)]
    [string]$SecretName,

    [Parameter(Mandatory)]
    [string]$KubernetesSecret,

    [Parameter(Mandatory)]
    [string]$Context,

    [string]$Namespace = "euroflow",

    [string]$SecretKey = "password",

    [string]$Version
)

$ErrorActionPreference = "Stop"

$Arguments = @(
    "keyvault", "secret", "show",
    "--vault-name", $VaultName,
    "--name", $SecretName,
    "-o", "json"
)

if ($Version) {
    $Arguments += @("--version", $Version)
}

try {
    $Raw = az @Arguments

    if ($LASTEXITCODE -ne 0) {
        throw "Managed secret retrieval failed."
    }

    $Managed = ($Raw -join "`n") | ConvertFrom-Json

    if (
        [string]::IsNullOrWhiteSpace($Managed.value) -or
        -not $Managed.attributes.enabled
    ) {
        throw "Managed secret unavailable."
    }

    $Data = @{}

    $Data[$SecretKey] = [Convert]::ToBase64String(
        [Text.Encoding]::UTF8.GetBytes($Managed.value)
    )

    $Manifest = @{
        apiVersion = "v1"
        kind = "Secret"
        metadata = @{
            name = $KubernetesSecret
            namespace = $Namespace
            annotations = @{
                "euroflow.io/managed-secret-version" =
                    ($Managed.id.Split("/")[-1])
            }
        }
        type = "Opaque"
        data = $Data
    }

    $Previous = $ErrorActionPreference

    try {
        $ErrorActionPreference = "Continue"

        $Output = $Manifest |
            ConvertTo-Json -Depth 10 -Compress |
            kubectl --context $Context create -f - 2>&1

        $Code = $LASTEXITCODE
    }
    finally {
        $ErrorActionPreference = $Previous
    }

    if ($Code -ne 0) {
        if (($Output -join "`n") -match 'AlreadyExists') {
            throw "Existing Kubernetes Secret overwrite blocked."
        }

        throw "Kubernetes Secret creation failed."
    }

    Write-Host "Managed secret synchronized."
}
finally {
    $Raw = $null
    $Managed = $null
    $Data = $null
    $Manifest = $null
}