[CmdletBinding()]
param(
    [ValidateSet("local", "aws", "azure")]
    [string]$Platform = "local",

    [Parameter(Mandatory = $true)]
    [ValidatePattern("^[A-Za-z0-9_-]{22}$")]
    [string]$ClusterId,

    [Parameter(Mandatory = $true)]
    [string]$OutputDirectory,

    [switch]$RuntimeOnly
)

$ErrorActionPreference = "Stop"

$Root = Split-Path $PSScriptRoot -Parent
$Utf8 = New-Object System.Text.UTF8Encoding($false)

$StorageClass = @{
    local = "standard"
    aws = "gp3"
    azure = "managed-csi"
}[$Platform]

$StorageSize = @{
    local = "2Gi"
    aws = "8Gi"
    azure = "8Gi"
}[$Platform]

if (Test-Path $OutputDirectory) {
    throw "Output directory already exists. Use a new directory."
}

New-Item -ItemType Directory `
    -Path $OutputDirectory | Out-Null

function Write-Manifest {
    param(
        [string]$Name,
        $Object
    )

    $Destination = Join-Path $OutputDirectory $Name

    [IO.File]::WriteAllText(
        $Destination,
        (($Object | ConvertTo-Json -Depth 100) + "`n"),
        $Utf8
    )
}

$Service = @{
    apiVersion = "v1"
    kind = "Service"
    metadata = @{
        name = "kafka"
        namespace = "euroflow"
    }
    spec = @{
        clusterIP = "None"
        publishNotReadyAddresses = $true
        selector = @{
            app = "kafka"
        }
        ports = @(
            @{
                name = "internal"
                port = 29092
                targetPort = 29092
            },
            @{
                name = "controller"
                port = 29093
                targetPort = 29093
            }
        )
    }
}

Write-Manifest "00-service.json" $Service

$Pdb = @{
    apiVersion = "policy/v1"
    kind = "PodDisruptionBudget"
    metadata = @{
        name = "kafka"
        namespace = "euroflow"
    }
    spec = @{
        minAvailable = 2
        selector = @{
            matchLabels = @{
                app = "kafka"
            }
        }
    }
}

Write-Manifest "01-pdb.json" $Pdb

foreach ($Ordinal in 0..2) {

    $Pvc = @{
        apiVersion = "v1"
        kind = "PersistentVolumeClaim"
        metadata = @{
            name = "data-kafka-$Ordinal"
            namespace = "euroflow"
        }
        spec = @{
            accessModes = @("ReadWriteOnce")
            storageClassName = $StorageClass
            resources = @{
                requests = @{
                    storage = $StorageSize
                }
            }
        }
    }

    Write-Manifest "10-pvc-$Ordinal.json" $Pvc

    $Template = Join-Path $Root `
        "infra/kubernetes/verification/isolated/kafka-$Ordinal.json"

    $Deployment = Get-Content $Template -Raw |
        ConvertFrom-Json

    $PodSpec = $Deployment.spec.template.spec

    $Kafka = @(
        $PodSpec.containers |
            Where-Object name -eq "kafka"
    )[0]

    if (-not $Kafka) {
        throw "Kafka container missing from template."
    }

    $Cluster = @(
        $Kafka.env |
            Where-Object name -eq "CLUSTER_ID"
    )[0]

    $Cluster.value = $ClusterId

    $ExistingStorage = @(
        $Kafka.env |
            Where-Object name -eq "EUROFLOW_REQUIRE_EXISTING_STORAGE"
    )[0]

    if (-not $ExistingStorage) {
        throw "Existing-storage guard missing."
    }

    $SecurityVolume = @(
        $PodSpec.volumes |
            Where-Object name -eq "kafka-security"
    )[0]

    if (-not $SecurityVolume) {
        throw "Kafka security volume missing."
    }

    $Keys = @(
        "broker.p12",
        "truststore.p12",
        "store-password",
        "broker-jaas"
    )

    if ($RuntimeOnly) {
        $ExistingStorage.value = "true"
        $SecretName = "euroflow-kafka-runtime-$Ordinal"
    }
    else {
        $ExistingStorage.value = "false"
        $SecretName = "euroflow-kafka-broker-$Ordinal"
        $Keys += "scram-bootstrap"
    }

    $SecurityVolume.secret.secretName = $SecretName

    $SecurityVolume.secret.items = @(
        foreach ($Key in $Keys) {
            @{
                key = $Key
                path = "$Ordinal/$Key"
            }
        }
    )

    Write-Manifest "20-broker-$Ordinal.json" $Deployment

    Write-Host "PASS: Broker $Ordinal manifest generated"
}

Write-Host "Platform: $Platform"
Write-Host "Storage class: $StorageClass"
Write-Host "Storage size: $StorageSize"
Write-Host "Runtime-only credentials: $RuntimeOnly"
Write-Host "PASS: Isolated Kafka HA manifests generated"