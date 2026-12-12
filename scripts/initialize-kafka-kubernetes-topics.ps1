param(
    [string]$Context = "",
    [string]$Pod = "kafka-admin"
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

$Root = Split-Path $PSScriptRoot -Parent

$Policy = Get-Content (
    Join-Path $Root "infra\kafka\acl-policy.json"
) -Raw | ConvertFrom-Json

$Bootstrap = "kafka-0.kafka.euroflow.svc.cluster.local:29092,kafka-1.kafka.euroflow.svc.cluster.local:29092,kafka-2.kafka.euroflow.svc.cluster.local:29092"

function Invoke-Kafka {
    param(
        [string]$Tool,
        [string[]]$Arguments
    )

    kubectl --context $Context -n euroflow `
        exec $Pod -- `
        "/opt/kafka/bin/$Tool" `
        --bootstrap-server $Bootstrap `
        --command-config /run/kafka-client/client.properties `
        @Arguments

    if ($LASTEXITCODE -ne 0) {
        throw "Kafka operation failed: $Tool"
    }
}

$Topics = @(
    foreach ($Entry in $Policy.PSObject.Properties) {
        $Entry.Value.Read
        $Entry.Value.Write
    }
) | Sort-Object -Unique

if (@($Topics).Count -ne 8) {
    throw "Unexpected application topic count."
}

foreach ($Topic in $Topics) {
    foreach ($Name in @($Topic, "$Topic.DLT")) {

        Invoke-Kafka "kafka-topics.sh" @(
            "--create",
            "--if-not-exists",
            "--topic", $Name,
            "--partitions", "3",
            "--replication-factor", "3",
            "--config", "min.insync.replicas=2",
            "--config", "unclean.leader.election.enable=false"
        )
    }
}

foreach ($Entry in $Policy.PSObject.Properties) {

    $Service = $Entry.Name
    $Principal = "User:$Service"

    foreach ($Topic in $Entry.Value.Read) {

        Invoke-Kafka "kafka-acls.sh" @(
            "--add",
            "--allow-principal", $Principal,
            "--operation", "Read",
            "--operation", "Describe",
            "--topic", $Topic
        )

        Invoke-Kafka "kafka-acls.sh" @(
            "--add",
            "--allow-principal", $Principal,
            "--operation", "Write",
            "--operation", "Describe",
            "--topic", "$Topic.DLT"
        )
    }

    foreach ($Topic in $Entry.Value.Write) {

        Invoke-Kafka "kafka-acls.sh" @(
            "--add",
            "--allow-principal", $Principal,
            "--operation", "Write",
            "--operation", "Describe",
            "--topic", $Topic
        )
    }

    Invoke-Kafka "kafka-acls.sh" @(
        "--add",
        "--allow-principal", $Principal,
        "--operation", "Read",
        "--group", "$Service-v1"
    )

    Invoke-Kafka "kafka-acls.sh" @(
        "--add",
        "--allow-principal", $Principal,
        "--operation", "IdempotentWrite",
        "--cluster"
    )

    Write-Host "PASS: Least-privilege ACLs - $Service" `
        -ForegroundColor Green
}

Invoke-Kafka "kafka-topics.sh" @(
    "--create",
    "--if-not-exists",
    "--topic", "euroflow.ha.verification",
    "--partitions", "3",
    "--replication-factor", "3",
    "--config", "min.insync.replicas=2",
    "--config", "unclean.leader.election.enable=false"
)

Invoke-Kafka "kafka-acls.sh" @(
    "--add",
    "--allow-principal", "User:kafka-verification",
    "--operation", "Read",
    "--operation", "Write",
    "--operation", "Describe",
    "--topic", "euroflow.ha.verification"
)

Invoke-Kafka "kafka-acls.sh" @(
    "--add",
    "--allow-principal", "User:kafka-verification",
    "--operation", "Read",
    "--group", "ha-test-",
    "--resource-pattern-type", "prefixed"
)

Invoke-Kafka "kafka-acls.sh" @(
    "--add",
    "--allow-principal", "User:kafka-verification",
    "--operation", "IdempotentWrite",
    "--cluster"
)

Invoke-Kafka "kafka-topics.sh" @("--describe")

Invoke-Kafka "kafka-acls.sh" @("--list")

Write-Host "KUBERNETES KAFKA TOPICS AND ACLS PROVISIONED" `
    -ForegroundColor Green