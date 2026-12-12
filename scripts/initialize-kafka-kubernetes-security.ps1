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
    throw "This provisioning script currently supports only the isolated local verification cluster."
}

$Utf8 = [System.Text.UTF8Encoding]::new($false)

$Secrets = Join-Path $env:LOCALAPPDATA `
    $EuroFlowSecretDirectory

function Assert-Success {
    param([string]$Operation)

    if ($LASTEXITCODE -ne 0) {
        throw "$Operation failed."
    }
}

function New-Password {
    $Bytes = New-Object byte[] 32
    $Rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()

    try {
        $Rng.GetBytes($Bytes)
        return [Convert]::ToBase64String($Bytes)
    }
    finally {
        $Rng.Dispose()
    }
}

function Write-Text {
    param([string]$Path, [string]$Content)

    [System.IO.File]::WriteAllText(
        $Path,
        $Content + "`n",
        $Utf8
    )
}

function Publish-Secret {
    param(
        [string]$Name,
        [string]$Directory
    )

    $Data = @{}

    foreach ($File in Get-ChildItem $Directory -File) {
        $Data[$File.Name] = [Convert]::ToBase64String(
            [System.IO.File]::ReadAllBytes($File.FullName)
        )
    }

    $Manifest = @{
        apiVersion = "v1"
        kind = "Secret"
        metadata = @{
            name = $Name
            namespace = "euroflow"
        }
        type = "Opaque"
        data = $Data
    }

    $Manifest | ConvertTo-Json -Depth 10 -Compress |
        kubectl --context $Context apply `
            --server-side `
            --field-manager=euroflow-kafka-provisioning `
            -f -

    Assert-Success "Secret provisioning: $Name"
}

kubectl --context $Context get namespace euroflow |
    Out-Null

Assert-Success "Namespace verification"

if (Test-Path $Secrets) {
    throw "Credential directory already exists. Do not overwrite existing Kafka identities."
}

New-Item -ItemType Directory -Path $Secrets |
    Out-Null

$Identity = [System.Security.Principal.WindowsIdentity]::GetCurrent().Name

icacls $Secrets /inheritance:r `
    /grant:r "${Identity}:(OI)(CI)F" |
    Out-Null

Assert-Success "Credential directory protection"

$Tls = Join-Path $Secrets "tls"
$Broker = Join-Path $Secrets "broker"
$Clients = Join-Path $Secrets "clients"

foreach ($Directory in @($Tls, $Broker, $Clients)) {
    New-Item -ItemType Directory -Path $Directory |
        Out-Null
}

$StorePassword = New-Password
$Passwords = @{}

$Users = @(
    "kafka-broker",
    "kafka-admin",
    "kafka-verification",
    "order-service",
    "inventory-service",
    "shipment-service"
)

foreach ($User in $Users) {
    $Passwords[$User] = New-Password
}

Write-Text (Join-Path $Secrets "scram.json") (
    $Passwords | ConvertTo-Json
)

Write-Text (Join-Path $Tls "store-password.txt") `
    $StorePassword

$env:EUROFLOW_STORE_PASSWORD = $StorePassword

try {
    $Ca = Join-Path $Tls "ca.p12"
    $CaCert = Join-Path $Tls "ca.crt"
    $Truststore = Join-Path $Tls "truststore.p12"

    keytool -genkeypair `
        -alias euroflow-ca `
        -keyalg RSA `
        -keysize 3072 `
        -validity 3650 `
        -dname "CN=EuroFlow-Kubernetes-CA,O=EuroFlow" `
        -ext "bc=ca:true" `
        -ext "ku=keyCertSign,cRLSign" `
        -storetype PKCS12 `
        -keystore $Ca `
        -storepass:env EUROFLOW_STORE_PASSWORD

    Assert-Success "CA generation"

    keytool -exportcert -rfc `
        -alias euroflow-ca `
        -keystore $Ca `
        -storepass:env EUROFLOW_STORE_PASSWORD `
        -file $CaCert

    Assert-Success "CA export"

    keytool -importcert -noprompt `
        -alias euroflow-ca `
        -file $CaCert `
        -keystore $Truststore `
        -storetype PKCS12 `
        -storepass:env EUROFLOW_STORE_PASSWORD

    Assert-Success "Truststore generation"

    foreach ($Ordinal in 0..2) {

        $Name = "kafka-$Ordinal"
        $Dns = "$Name.kafka.euroflow.svc.cluster.local"

        $Store = Join-Path $Broker "$Name.p12"
        $Csr = Join-Path $Tls "$Name.csr"
        $Cert = Join-Path $Tls "$Name.crt"

        $San = "SAN=dns:$Dns,dns:$Name,dns:localhost"

        keytool -genkeypair `
            -alias broker `
            -keyalg RSA `
            -keysize 3072 `
            -validity 365 `
            -dname "CN=$Name,O=EuroFlow" `
            -ext $San `
            -storetype PKCS12 `
            -keystore $Store `
            -storepass:env EUROFLOW_STORE_PASSWORD

        Assert-Success "Broker key generation: $Name"

        keytool -certreq `
            -alias broker `
            -keystore $Store `
            -storepass:env EUROFLOW_STORE_PASSWORD `
            -file $Csr

        Assert-Success "Broker CSR: $Name"

        keytool -gencert -rfc `
            -alias euroflow-ca `
            -keystore $Ca `
            -storepass:env EUROFLOW_STORE_PASSWORD `
            -infile $Csr `
            -outfile $Cert `
            -validity 365 `
            -ext $San `
            -ext "EKU=serverAuth,clientAuth" `
            -ext "KU=digitalSignature,keyEncipherment"

        Assert-Success "Broker certificate: $Name"

        keytool -importcert -noprompt `
            -alias euroflow-ca `
            -file $CaCert `
            -keystore $Store `
            -storepass:env EUROFLOW_STORE_PASSWORD

        Assert-Success "Broker CA import: $Name"

        keytool -importcert -noprompt `
            -alias broker `
            -file $Cert `
            -keystore $Store `
            -storepass:env EUROFLOW_STORE_PASSWORD

        Assert-Success "Broker certificate import: $Name"

        Write-Host "PASS: TLS certificate - $Name" `
            -ForegroundColor Green
    }

    Copy-Item $Truststore $Broker

    Write-Text (Join-Path $Broker "store-password") `
        $StorePassword

    $BrokerPassword = $Passwords["kafka-broker"]

    $Jaas = 'org.apache.kafka.common.security.scram.ScramLoginModule required username="kafka-broker" password="' +
        $BrokerPassword + '";'

    Write-Text (Join-Path $Broker "broker-jaas") $Jaas

    foreach ($User in $Users) {

        if ($User -eq "kafka-broker") {
            continue
        }

        $Directory = Join-Path $Clients $User

        New-Item -ItemType Directory -Path $Directory |
            Out-Null

        Copy-Item $Truststore $Directory

        $Password = $Passwords[$User]

        $ClientJaas = 'org.apache.kafka.common.security.scram.ScramLoginModule required username="' +
            $User + '" password="' + $Password + '";'

        $Properties = @"
security.protocol=SASL_SSL
sasl.mechanism=SCRAM-SHA-512
sasl.jaas.config=$ClientJaas
ssl.truststore.location=/run/kafka-client/truststore.p12
ssl.truststore.type=PKCS12
ssl.truststore.password=$StorePassword
ssl.endpoint.identification.algorithm=https
request.timeout.ms=15000
default.api.timeout.ms=30000
"@

        Write-Text (
            Join-Path $Directory "client.properties"
        ) $Properties

        $SpringProperties = @"
spring.kafka.properties.security.protocol=SASL_SSL
spring.kafka.properties.sasl.mechanism=SCRAM-SHA-512
spring.kafka.properties.sasl.jaas.config=$ClientJaas
spring.kafka.properties.ssl.truststore.location=/run/kafka-client/truststore.p12
spring.kafka.properties.ssl.truststore.type=PKCS12
spring.kafka.properties.ssl.truststore.password=$StorePassword
spring.kafka.properties.ssl.endpoint.identification.algorithm=https
"@

        Write-Text (
            Join-Path $Directory "application.properties"
        ) $SpringProperties

        Publish-Secret `
            "euroflow-kafka-client-$User" `
            $Directory
    }

    Write-Host "KAFKA CERTIFICATES AND CLIENT SECRETS PROVISIONED" `
        -ForegroundColor Green
}
finally {
    Remove-Item Env:EUROFLOW_STORE_PASSWORD `
        -ErrorAction SilentlyContinue
}