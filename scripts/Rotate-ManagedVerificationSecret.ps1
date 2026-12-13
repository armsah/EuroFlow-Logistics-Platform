param(
    [Parameter(Mandatory)]
    [string]$VaultName
)

$ErrorActionPreference = "Stop"

$Name = "rotation-verification"

$Previous = az keyvault secret show `
    --vault-name $VaultName `
    --name $Name `
    --query id -o tsv

if ($LASTEXITCODE -ne 0 -or -not $Previous) {
    throw "Previous secret version unavailable."
}

$Bytes = New-Object byte[] 48
$Generator = [Security.Cryptography.RandomNumberGenerator]::Create()

$Directory = Join-Path $env:TEMP (
    "euroflow-rotation-" + [Guid]::NewGuid().ToString("N")
)

New-Item -ItemType Directory -Path $Directory |
    Out-Null

try {
    $Identity = [Security.Principal.WindowsIdentity]::GetCurrent().Name

    icacls $Directory /inheritance:r `
        /grant:r "${Identity}:(OI)(CI)F" | Out-Null

    if ($LASTEXITCODE -ne 0) {
        throw "Temporary directory protection failed."
    }

    $Generator.GetBytes($Bytes)
    $Credential = [Convert]::ToBase64String($Bytes)

    $File = Join-Path $Directory "credential"

    [IO.File]::WriteAllText(
        $File,
        $Credential,
        (New-Object System.Text.UTF8Encoding($false))
    )

    $New = az keyvault secret set `
        --vault-name $VaultName `
        --name $Name `
        --file $File `
        --encoding utf-8 `
        --query id -o tsv

    if ($LASTEXITCODE -ne 0 -or $New -eq $Previous) {
        throw "Secret rotation failed."
    }

    $Actual = az keyvault secret show `
        --id $New `
        --query value -o tsv

    if ($LASTEXITCODE -ne 0 -or $Actual -cne $Credential) {
        throw "New credential verification failed."
    }

    az keyvault secret set-attributes `
        --id $Previous `
        --enabled false -o none

    if ($LASTEXITCODE -ne 0) {
        throw "Previous version disabling failed."
    }

    Write-Host "PASS: Managed credential rotation"
}
finally {
    $Generator.Dispose()
    [Array]::Clear($Bytes,0,$Bytes.Length)

    Remove-Item $Directory -Recurse -Force `
        -ErrorAction SilentlyContinue

    $Credential = $null
    $Actual = $null
}