param(
    [string]$Context = ""
)


if ([string]::IsNullOrWhiteSpace($Context)) {
    $Context = $env:EUROFLOW_KUBE_CONTEXT
}

if ([string]::IsNullOrWhiteSpace($Context)) {
    $Context = "kind-euroflow-ha"
}

$EuroFlowContext = $Context

if ($EuroFlowContext -notin @(
    "kind-euroflow-ha",
    "kind-euroflow-ha-fresh"
)) {
    throw "Unsupported local verification context."
}

$EuroFlowSecretDirectory = "EuroFlow\kubernetes-kafka-ha-secrets"

if ($EuroFlowContext -eq "kind-euroflow-ha-fresh") {
    $EuroFlowSecretDirectory = "EuroFlow\kubernetes-kafka-ha-fresh-secrets"
}

$ErrorActionPreference = "Stop"

if ($Context -ne $EuroFlowContext) {
    throw "Only the isolated local verification cluster is supported."
}

$Secrets = Join-Path $env:LOCALAPPDATA `
    $EuroFlowSecretDirectory

$Passwords = Get-Content `
    (Join-Path $Secrets "scram.json") -Raw |
    ConvertFrom-Json

$Utf8 = [System.Text.UTF8Encoding]::new($false)

$Records = @()

foreach ($Entry in $Passwords.PSObject.Properties) {

    $User = $Entry.Name
    $Password = [string]$Entry.Value

    $Salt = New-Object byte[] 32

    $Rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()

    try {
        $Rng.GetBytes($Salt)
    }
    finally {
        $Rng.Dispose()
    }

    $Kdf = [System.Security.Cryptography.Rfc2898DeriveBytes]::new(
        $Password,
        $Salt,
        8192,
        [System.Security.Cryptography.HashAlgorithmName]::SHA512
    )

    try {
        $SaltedPassword = $Kdf.GetBytes(64)
    }
    finally {
        $Kdf.Dispose()
    }

    $Salt64 = [Convert]::ToBase64String($Salt)

    $Password64 = [Convert]::ToBase64String(
        $SaltedPassword
    )

    $Records += (
        'SCRAM-SHA-512=[name=' + $User +
        ',iterations=8192,salt="' + $Salt64 +
        '",saltedpassword="' + $Password64 + '"]'
    )
}

$Broker = Join-Path $Secrets "broker"

foreach ($Ordinal in 0..2) {

    $Name = "kafka-$Ordinal"

    $Data = @{}

    $Files = @{
        "broker.p12" = "$Name.p12"
        "truststore.p12" = "truststore.p12"
        "store-password" = "store-password"
        "broker-jaas" = "broker-jaas"
    }

    foreach ($Key in $Files.Keys) {

        $Data[$Key] = [Convert]::ToBase64String(
            [System.IO.File]::ReadAllBytes(
                (Join-Path $Broker $Files[$Key])
            )
        )
    }

    $Data["scram-bootstrap"] = [Convert]::ToBase64String(
        $Utf8.GetBytes(($Records -join "`n") + "`n")
    )

    $Manifest = @{
        apiVersion = "v1"
        kind = "Secret"
        metadata = @{
            name = "euroflow-kafka-broker-$Ordinal"
            namespace = "euroflow"
        }
        type = "Opaque"
        data = $Data
    }

    $Manifest | ConvertTo-Json -Depth 10 -Compress |
        kubectl --context $Context apply `
            --server-side `
            --field-manager=euroflow-kafka-bootstrap `
            -f -

    if ($LASTEXITCODE -ne 0) {
        throw "Broker secret provisioning failed: $Name"
    }

    Write-Host "PASS: Broker secret - $Name" `
        -ForegroundColor Green
}

Write-Host "OFFLINE SCRAM BOOTSTRAP SECRETS PROVISIONED" `
    -ForegroundColor Green