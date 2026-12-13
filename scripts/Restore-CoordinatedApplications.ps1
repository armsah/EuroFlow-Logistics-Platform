param(
    [Parameter(Mandatory)]
    [string]$Network,

    [Parameter(Mandatory)]
    [string]$ConfigurationFile
)

$ErrorActionPreference = "Stop"

$Config = Get-Content $ConfigurationFile -Raw |
    ConvertFrom-Json

$Context = "kind-euroflow-ha-fresh"

$NetworkInfo = docker network inspect $Network

if ($LASTEXITCODE -ne 0) {
    throw "Recovery network missing."
}

$NetworkInfo = ($NetworkInfo -join "`n") |
    ConvertFrom-Json

if (
    $Network -notmatch '^ef-dr-' -or
    $NetworkInfo[0].Internal -ne $true
) {
    throw "Non-isolated network rejected."
}

$Root = Join-Path $env:LOCALAPPDATA "EuroFlow"

$Temporary = Join-Path $Root "$Network-applications"

$Containers = @()

$Services = @(
    @{Name="order-service"; Key="order"; Port=8081},
    @{Name="inventory-service"; Key="inventory"; Port=8083},
    @{Name="shipment-service"; Key="shipment"; Port=8084}
)

try {
    New-Item -ItemType Directory -Force `
        -Path $Temporary | Out-Null

    $User = [Security.Principal.WindowsIdentity]::GetCurrent().Name

    icacls $Temporary /inheritance:r `
        /grant:r "${User}:(OI)(CI)F" | Out-Null

    if ($LASTEXITCODE -ne 0) {
        throw "Credential directory protection failed."
    }

    $Raw = kubectl --context $Context -n euroflow `
        get configmap euroflow-backend-config -o json

    if ($LASTEXITCODE -ne 0) {
        throw "Application configuration unavailable."
    }

    $Common = ($Raw -join "`n") | ConvertFrom-Json

    $Raw = kubectl --context $Context -n euroflow `
        get secret euroflow-backend-secrets -o json

    if ($LASTEXITCODE -ne 0) {
        throw "Application authentication configuration unavailable."
    }

    $Authentication = ($Raw -join "`n") |
        ConvertFrom-Json

    foreach ($Service in $Services) {

        $Name = $Service.Name
        $Key = $Service.Key
        $Port = $Service.Port

        $Runtime = Get-Content (
            Join-Path $Config.DatabaseCredentials `
                "$Key-runtime.json"
        ) -Raw | ConvertFrom-Json

        $Manifest = Get-Content (
            ".\infra\kubernetes\verification\secure-applications\deployment-$Name.json"
        ) -Raw | ConvertFrom-Json

        $Environment = @{}

        foreach ($Property in $Common.data.PSObject.Properties) {
            $Environment[$Property.Name] = $Property.Value
        }

        foreach ($Property in $Authentication.data.PSObject.Properties) {
            $Environment[$Property.Name] = [Text.Encoding]::UTF8.GetString(
                [Convert]::FromBase64String($Property.Value)
            )
        }

        foreach (
            $Variable in
            $Manifest.spec.template.spec.containers[0].env
        ) {
            if ($null -ne $Variable.value) {
                $Environment[$Variable.name] = $Variable.value
            }
        }

        $Environment["POSTGRES_HOST"] = "postgres"
        $Environment["POSTGRES_PORT"] = "5432"
        $Environment["POSTGRES_DB"] = $Runtime.database
        $Environment["POSTGRES_USER"] = $Runtime.username
        $Environment["POSTGRES_PASSWORD"] = $Runtime.password

        $Environment["SPRING_DATASOURCE_URL"] = (
            "jdbc:postgresql://postgres:5432/" +
            $Runtime.database +
            "?sslmode=verify-full&sslrootcert=/run/postgres-client-ca/ca.crt"
        )

        $Environment["SPRING_FLYWAY_ENABLED"] = "false"
        $Environment["SPRING_JPA_HIBERNATE_DDL_AUTO"] = "validate"

        $Environment["KAFKA_BOOTSTRAP_SERVERS"] = (
            "kafka-0.kafka.euroflow.svc.cluster.local:29092," +
            "kafka-1.kafka.euroflow.svc.cluster.local:29092," +
            "kafka-2.kafka.euroflow.svc.cluster.local:29092"
        )

        $Environment["KAFKA_TOPIC_REPLICATION_FACTOR"] = "3"
        $Environment["KAFKA_MESSAGING_ENABLED"] = "true"
        $Environment["KAFKA_LISTENER_ENABLED"] = "true"

        $Environment["SPRING_CONFIG_IMPORT"] = (
            "file:/run/kafka-client/application.properties"
        )

        $Environment["SPRING_PROFILES_ACTIVE"] = "postgres"
        $Environment["JAVA_TOOL_OPTIONS"] = "-Xms128m -Xmx384m"

        $EnvFile = Join-Path $Temporary "$Name.env"

        $Lines = foreach ($Variable in $Environment.Keys) {

            $Value = [string]$Environment[$Variable]

            if ($Value -match '[\r\n]') {
                throw "Multiline environment variable rejected."
            }

            "$Variable=$Value"
        }

        [IO.File]::WriteAllLines(
            $EnvFile,
            [string[]]$Lines,
            (New-Object System.Text.UTF8Encoding($false))
        )

        $ClientDirectory = Join-Path `
            $Config.KafkaCredentials "clients\$Name"

        foreach ($File in @(
            "application.properties",
            "truststore.p12"
        )) {
            if (-not (Test-Path (
                Join-Path $ClientDirectory $File
            ))) {
                throw "Recovered Kafka client material missing."
            }
        }

        $Container = "$Network-$Name"

        $Image = $Config.ApplicationImages.$Key

        docker run -d `
            --name $Container `
            --network $Network `
            --network-alias $Name `
            --memory 768m `
            --cpus 1 `
            --security-opt no-new-privileges `
            --cap-drop ALL `
            --env-file $EnvFile `
            -v "${ClientDirectory}:/run/kafka-client:ro" `
            -v "$($Config.DatabaseTLS)/ca.crt:/run/postgres-client-ca/ca.crt:ro" `
            $Image | Out-Null

        if ($LASTEXITCODE -ne 0) {
            throw "Application startup failed: $Name"
        }

        $Containers += $Container

        Remove-Item $EnvFile -Force

        Write-Host "STARTED: $Name"
    }

    $Results = @()

    foreach ($Service in $Services) {

        $Name = $Service.Name
        $Port = $Service.Port
        $Container = "$Network-$Name"

        $Ready = $false

        for ($i = 0; $i -lt 60; $i++) {

            $OldPreference = $ErrorActionPreference
            $ErrorActionPreference = "Continue"

            try {
                $Output = docker run --rm `
                    --network $Network `
                    postgres:17-alpine `
                    wget -qO- `
                    "http://${Name}:${Port}/actuator/health" 2>$null

                $ExitCode = $LASTEXITCODE
            }
            finally {
                $ErrorActionPreference = $OldPreference
            }

            if (
                $ExitCode -eq 0 -and
                ($Output -join "") -match '"status"\s*:\s*"UP"'
            ) {
                $Ready = $true
                break
            }

            Start-Sleep -Seconds 2
        }

        if (-not $Ready) {
            docker logs --tail 60 $Container
            throw "Recovered application health failed: $Name"
        }

        $Results += [PSCustomObject]@{
            Service = $Name
            Port = $Port
            Health = "UP"
            Result = "PASS"
        }

        Write-Host "PASS: $Name recovered and healthy" `
            -ForegroundColor Green
    }

    $Results | Format-Table -AutoSize

    @{
        VerifiedAt = [DateTime]::UtcNow.ToString("o")
        IsolatedNetwork = $Network
        ApplicationsVerified = $Results.Count
        ApplicationStartupVerified = $true
        RecoveredKafkaCredentialsUsed = $true
        RecoveredPostgresCredentialsUsed = $true
        PostgreSQLTLSMode = "verify-full"
        BusinessWorkflowVerified = $false
        Results = $Results
        Result = "PASS"
    } | ConvertTo-Json -Depth 10 |
        Set-Content (
            Join-Path $Root `
                "milestone-reports\coordinated-application-recovery.json"
        )

    Write-Host "COORDINATED APPLICATION RECOVERY PASS" `
        -ForegroundColor Green
}
finally {
    $ErrorActionPreference = "Continue"

    foreach ($Container in $Containers) {
        docker rm -f $Container | Out-Null
    }

    Remove-Item $Temporary -Recurse -Force `
        -ErrorAction SilentlyContinue
}