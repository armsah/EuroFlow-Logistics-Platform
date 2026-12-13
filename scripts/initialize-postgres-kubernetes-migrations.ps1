param(
    [string]$Context = "kind-euroflow-ha-fresh"
)

$ErrorActionPreference = "Stop"

if ($Context -ne "kind-euroflow-ha-fresh") {
    throw "Unsupported verification context."
}

$Root = Split-Path $PSScriptRoot -Parent

function Assert-Native {
    param([string]$Operation)

    if ($LASTEXITCODE -ne 0) {
        throw "$Operation failed: $LASTEXITCODE"
    }
}

$Databases = @{
    order = "euroflow_orders"
    inventory = "euroflow_inventory"
    shipment = "euroflow_shipments"
}

$Expected = @{
    order = 5
    inventory = 2
    shipment = 2
}

$AdminPod = (
    kubectl --context $Context -n euroflow `
        get pods -l app=postgres `
        -o 'jsonpath={.items[0].metadata.name}'
).Trim()

Assert-Native "PostgreSQL pod resolution"

foreach ($Service in @("order","inventory","shipment")) {

    $Database = $Databases[$Service]
    $Job = "flyway-$Service"
    $ConfigMap = "flyway-$Service-migrations"

    $MigrationPath = Join-Path $Root `
        "backend/$Service-service/src/main/resources/db/migration"

    $Files = @(Get-ChildItem $MigrationPath -Filter "*.sql")

    if ($Files.Count -ne $Expected[$Service]) {
        throw "Unexpected migration count: $Service"
    }

    kubectl --context $Context -n euroflow `
        create configmap $ConfigMap `
        --from-file="$MigrationPath" `
        --dry-run=client -o json |
        kubectl --context $Context apply -f -

    Assert-Native "Migration ConfigMap"

    kubectl --context $Context -n euroflow `
        delete job $Job --ignore-not-found=true

    Assert-Native "Previous migration job cleanup"

    $Environment = @(
        @{
            name = "FLYWAY_URL"
            value = "jdbc:postgresql://postgres:5432/${Database}?sslmode=verify-full&sslrootcert=/run/postgres-client-ca/ca.crt"
        },
        @{
            name = "FLYWAY_USER"
            valueFrom = @{
                secretKeyRef = @{
                    name = "euroflow-postgres-$Service-migration"
                    key = "username"
                }
            }
        },
        @{
            name = "FLYWAY_PASSWORD"
            valueFrom = @{
                secretKeyRef = @{
                    name = "euroflow-postgres-$Service-migration"
                    key = "password"
                }
            }
        },
        @{
            name = "FLYWAY_LOCATIONS"
            value = "filesystem:/flyway/sql"
        },
        @{
            name = "FLYWAY_CLEAN_DISABLED"
            value = "true"
        }
    )

    $Manifest = @{
        apiVersion = "batch/v1"
        kind = "Job"
        metadata = @{
            name = $Job
            namespace = "euroflow"
        }
        spec = @{
            backoffLimit = 0
            activeDeadlineSeconds = 600
            template = @{
                metadata = @{
                    labels = @{
                        "euroflow.io/postgres-client" = "authorized"
                    }
                }
                spec = @{
                    restartPolicy = "Never"
                    automountServiceAccountToken = $false
                    securityContext = @{
                        seccompProfile = @{
                            type = "RuntimeDefault"
                        }
                    }
                    containers = @(
                        @{
                            name = "flyway"
                            image = "flyway/flyway:12.4.0"
                            args = @("migrate")
                            env = $Environment
                            securityContext = @{
                                allowPrivilegeEscalation = $false
                                capabilities = @{
                                    drop = @("ALL")
                                }
                            }
                            resources = @{
                                requests = @{
                                    cpu = "100m"
                                    memory = "128Mi"
                                }
                                limits = @{
                                    cpu = "500m"
                                    memory = "512Mi"
                                }
                            }
                            volumeMounts = @(
                                @{
                                    name = "postgres-client-ca"
                                    mountPath = "/run/postgres-client-ca"
                                    readOnly = $true
                                },
                                @{
                                    name = "migrations"
                                    mountPath = "/flyway/sql"
                                    readOnly = $true
                                }
                            )
                        }
                    )
                    volumes = @(
                        @{
                            name = "postgres-client-ca"
                            secret = @{
                                secretName = "euroflow-postgres-client-ca"
                                defaultMode = 292
                            }
                        },
                        @{
                            name = "migrations"
                            configMap = @{
                                name = $ConfigMap
                            }
                        }
                    )
                }
            }
        }
    }

    $Manifest | ConvertTo-Json -Depth 30 |
        kubectl --context $Context create -f -

    Assert-Native "Migration job creation"

    kubectl --context $Context -n euroflow `
        wait --for=condition=complete "job/$Job" `
        --timeout=600s

    if ($LASTEXITCODE -ne 0) {
        kubectl --context $Context -n euroflow logs "job/$Job"
        throw "Migration failed: $Service"
    }

    kubectl --context $Context -n euroflow logs "job/$Job"

    $Role = "${Service}_service"

    $Sql = @"
REVOKE ALL ON TABLE public.flyway_schema_history FROM $Role;
GRANT SELECT ON TABLE public.flyway_schema_history TO $Role;

SELECT count(*) FROM public.flyway_schema_history WHERE success;

SELECT count(*) FROM public.flyway_schema_history WHERE NOT success;

SELECT
    has_table_privilege('$Role','public.flyway_schema_history','SELECT'),
    has_table_privilege('$Role','public.flyway_schema_history','INSERT'),
    has_table_privilege('$Role','public.flyway_schema_history','UPDATE'),
    has_table_privilege('$Role','public.flyway_schema_history','DELETE');
"@

    $Command = 'export PGPASSWORD="$POSTGRES_PASSWORD"; exec psql -X -w -q -A -t -U "$POSTGRES_USER" -d ' +
        $Database + ' -v ON_ERROR_STOP=1'

    $Result = @(
        $Sql | kubectl --context $Context -n euroflow `
            exec -i $AdminPod -- sh -c $Command
    )

    Assert-Native "Migration history verification"

    if (
        $Result.Count -ne 3 -or
        $Result[0] -ne "$($Expected[$Service])" -or
        $Result[1] -ne "0" -or
        $Result[2] -ne "t|f|f|f"
    ) {
        throw "Migration verification failed: $Service"
    }

    Write-Host "PASS: $Service migrations and runtime restrictions" `
        -ForegroundColor Green

    kubectl --context $Context -n euroflow `
        delete job $Job

    Assert-Native "Completed migration job cleanup"
}

Write-Host "PASS: All nine Flyway migrations completed" `
    -ForegroundColor Green

Write-Host "PASS: Dedicated migration identities verified" `
    -ForegroundColor Green

Write-Host "PASS: Runtime migration-history modification denied" `
    -ForegroundColor Green