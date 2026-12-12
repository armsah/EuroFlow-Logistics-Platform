$ErrorActionPreference = "Stop"

$Root = Split-Path $PSScriptRoot -Parent
$Compose = Join-Path $Root "docker-compose.kafka-ha.yml"

$env:EUROFLOW_KAFKA_SECRETS = (
    Join-Path $env:LOCALAPPDATA "EuroFlow\kafka-ha-secrets"
).Replace('\', '/')

$Topic = "euroflow.ha.verification"
$Config = "/run/kafka-security/kafka-verification.properties"

function Invoke-KafkaTest {
    param(
        [string[]]$Arguments,
        [string]$InputMessage
    )

    $PreviousPreference = $ErrorActionPreference

    try {
        $ErrorActionPreference = "Continue"

        if ($InputMessage) {
            $Output = $InputMessage |
                docker compose -f $Compose @Arguments 2>&1
        }
        else {
            $Output = docker compose -f $Compose @Arguments 2>&1
        }

        $Code = $LASTEXITCODE

        return [PSCustomObject]@{
            ExitCode = $Code
            Output = ($Output | Out-String)
        }
    }
    finally {
        $ErrorActionPreference = $PreviousPreference
    }
}

$Message = "SECURITY-TEST-" + [guid]::NewGuid().ToString("N")

Write-Host "`n=== AUTHORIZED PRODUCER ===" -ForegroundColor Cyan

$Result = Invoke-KafkaTest -Arguments @(
    "exec", "-T", "kafka-1",
    "/opt/kafka/bin/kafka-console-producer.sh",
    "--bootstrap-server", "kafka-1:29092",
    "--producer.config", $Config,
    "--topic", $Topic,
    "--producer-property", "acks=all",
    "--producer-property", "delivery.timeout.ms=20000",
    "--producer-property", "request.timeout.ms=10000"
) -InputMessage $Message

if ($Result.ExitCode -ne 0 -or
    $Result.Output -match "AuthorizationException|AuthenticationException|ERROR") {
    throw "Authorized producer failed."
}

Write-Host "PASS: Authorized producer" -ForegroundColor Green

Write-Host "`n=== AUTHORIZED CONSUMER ===" -ForegroundColor Cyan

$Result = Invoke-KafkaTest -Arguments @(
    "exec", "-T", "kafka-2",
    "/opt/kafka/bin/kafka-console-consumer.sh",
    "--bootstrap-server", "kafka-2:29092",
    "--consumer.config", $Config,
    "--topic", $Topic,
    "--group", ("ha-test-" + [guid]::NewGuid().ToString("N")),
    "--from-beginning",
    "--timeout-ms", "15000"
)

if ($Result.Output -notmatch [regex]::Escape($Message)) {
    throw "Authorized consumer did not recover the message."
}

Write-Host "PASS: Authorized consumer" -ForegroundColor Green

Write-Host "`n=== UNAUTHORIZED TOPIC WRITE ===" -ForegroundColor Cyan

$Result = Invoke-KafkaTest -Arguments @(
    "exec", "-T", "kafka-1",
    "/opt/kafka/bin/kafka-console-producer.sh",
    "--bootstrap-server", "kafka-1:29092",
    "--producer.config", $Config,
    "--topic", "euroflow.order.created.v1",
    "--producer-property", "delivery.timeout.ms=15000",
    "--producer-property", "request.timeout.ms=5000",
    "--producer-property", "max.block.ms=15000"
) -InputMessage "UNAUTHORIZED-SECURITY-TEST"

if ($Result.Output -notmatch "TopicAuthorizationException|TOPIC_AUTHORIZATION_FAILED|Not authorized") {
    throw "Unauthorized topic write rejection not verified."
}

Write-Host "PASS: Unauthorized topic write rejected" -ForegroundColor Green

Write-Host "`n=== UNAUTHORIZED CONSUMER GROUP ===" -ForegroundColor Cyan

$Result = Invoke-KafkaTest -Arguments @(
    "exec", "-T", "kafka-1",
    "/opt/kafka/bin/kafka-console-consumer.sh",
    "--bootstrap-server", "kafka-1:29092",
    "--consumer.config", $Config,
    "--topic", $Topic,
    "--group", "order-service-v1",
    "--timeout-ms", "15000"
)

if ($Result.Output -notmatch "GroupAuthorizationException|GROUP_AUTHORIZATION_FAILED|Not authorized") {
    throw "Unauthorized consumer group rejection not verified."
}

Write-Host "PASS: Unauthorized consumer group rejected" -ForegroundColor Green

Write-Host "`n=== INVALID SCRAM CREDENTIALS ===" -ForegroundColor Cyan

$Secrets = Join-Path $env:LOCALAPPDATA `
    "EuroFlow\kafka-ha-secrets"

$Source = Join-Path $Secrets `
    "kafka-verification.properties"

$TemporaryFile = Join-Path $Secrets `
    "kafka-1\invalid-verification.properties"

$Original = Get-Content $Source -Raw

$Invalid = $Original -replace `
    'password="[^"]+"', `
    ('password="invalid-' + [guid]::NewGuid().ToString("N") + '"')

if ($Invalid -eq $Original) {
    throw "Unable to generate invalid credentials."
}

try {
    [System.IO.File]::WriteAllText(
        $TemporaryFile,
        $Invalid,
        [System.Text.UTF8Encoding]::new($false)
    )

    $Result = Invoke-KafkaTest -Arguments @(
        "exec", "-T", "kafka-1",
        "/opt/kafka/bin/kafka-topics.sh",
        "--bootstrap-server", "kafka-1:29092",
        "--command-config",
        "/run/kafka-security/invalid-verification.properties",
        "--list"
    )

    if ($Result.ExitCode -eq 0) {
        throw "SECURITY FAILURE: Invalid credentials accepted."
    }

    if ($Result.Output -notmatch `
        "SaslAuthenticationException|Authentication failed|invalid credentials|SASL_AUTHENTICATION_FAILED") {

        $Result.Output

        throw "Invalid credential rejection remains inconclusive."
    }

    Write-Host "PASS: Invalid SCRAM credentials rejected" `
        -ForegroundColor Green
}
finally {
    Remove-Item $TemporaryFile `
        -Force -ErrorAction SilentlyContinue
}

Write-Host "`nEUROFLOW KAFKA SECURITY VALIDATION PASSED" `
    -ForegroundColor Green