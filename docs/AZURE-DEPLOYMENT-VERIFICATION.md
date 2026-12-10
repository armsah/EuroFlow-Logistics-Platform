# Azure Deployment Verification

## Overview

EuroFlow was successfully deployed to Microsoft Azure and verified
through infrastructure, application, security, and authenticated
end-to-end testing on December 10-11, 2026.

## Infrastructure

| Component | Configuration |
|---|---|
| Cloud provider | Microsoft Azure |
| Region | West Europe |
| Infrastructure provisioning | Terraform |
| Kubernetes | Azure Kubernetes Service |
| AKS pricing tier | Free |
| Kubernetes version | 1.36 |
| Worker nodes | 2 |
| Worker VM size | Standard_D2s_v4 |
| Container registry | Azure Container Registry Basic |
| Database | Azure Database for PostgreSQL Flexible Server |
| PostgreSQL version | 17 |
| PostgreSQL SKU | Standard_B1ms |
| Database networking | Private delegated subnet |
| Database transport | TLS required |
| Kafka version | 4.1.1 |
| Kafka deployment | Kubernetes StatefulSet |
| Kafka persistent storage | 8 GiB Azure managed disk |
| Application deployment | Helm |
| Authentication | Microsoft Entra ID |
| Application access | Local Kubernetes port forwarding |

## Deployment Architecture

    Browser / Playwright
            |
    Kubernetes Port Forward
            |
    Angular / NGINX Dashboard
            |
    +-------+--------+----------+
    |                |          |
    Order         Inventory   Shipment
    Service       Service     Service
    |                |          |
    +------- Kafka Event Bus ---+
    |                |          |
    Orders DB    Inventory DB  Shipments DB
            |
    Azure PostgreSQL Flexible Server

All application images were retrieved from Azure Container Registry.

## Infrastructure Verification

- Terraform successfully provisioned 16 managed resources.
- Both AKS worker nodes reached Ready status.
- All four application repositories were available in ACR.
- Three application databases were provisioned.
- Kafka persistent storage was successfully bound.
- Eight business event topics and eight dead-letter topics were created.
- All four application deployments reached Ready status.
- All five application and Kafka pods were running without restarts
  at final deployment verification.

## Deployment Corrections

### Kafka Persistent Storage

Azure managed disk filesystems contain a lost+found directory.
Kafka rejected the filesystem root as its log directory.

The Kafka log directory was moved into a dedicated logs subdirectory.
The StatefulSet pod was recreated while preserving the persistent volume.

### Portable Dashboard DNS

The original NGINX configuration used Docker's embedded DNS resolver.

Runtime initialization now discovers the IPv4 DNS resolver from
/etc/resolv.conf and determines the Kubernetes service DNS suffix
when applicable.

Runtime configuration files are generated under /tmp/euroflow,
preserving compatibility with a read-only container filesystem.

The corrected dashboard was verified on both AKS and Docker Compose.

### PostgreSQL Configuration

The Kubernetes Secret was updated with the temporary Azure database
administrator credentials while preserving JWT authentication settings.

Credentials were not written into committed configuration files.

### Helm Configuration

Autoscaling and PodDisruptionBudgets were disabled for temporary
single-replica verification using the chart's existing configuration
properties. Production validation rules were preserved.

### Authentication Redirect

Browser authentication used the existing localhost redirect URI.
The numeric loopback address was not registered as an Entra redirect URI.

## Verification Results

| Verification | Result |
|---|---|
| Terraform provisioning | 16 resources created |
| AKS application deployments | 4/4 ready |
| Kafka broker | Ready |
| Kafka topics | 16/16 |
| Helm connectivity test | Passed |
| Backend health endpoints | 3/3 UP |
| Dashboard health endpoint | UP |
| Anonymous API rejection | 3/3 HTTP 401 |
| Public Playwright tests | 20/20 passed |
| Authenticated Playwright tests | 2/2 passed |
| Total end-to-end tests | 22/22 passed |
| Public test duration | 8.9 seconds |
| Authenticated test duration | 7.0 seconds |
| Distributed workflow duration | 6.1 seconds |

## Authenticated Business Workflow

The authenticated end-to-end test verified:

1. Authorized access to all three backend services.
2. Inventory creation.
3. Order creation.
4. Kafka-driven inventory reservation.
5. Shipment creation.
6. Shipment lifecycle transitions.
7. Order delivery confirmation.
8. Final inventory consistency.

The successful workflow demonstrated operational integration between
the application services, Kafka, PostgreSQL, and Entra ID authentication.

## Infrastructure Destruction

The temporary Azure environment was destroyed after verification.

| Cleanup verification | Result |
|---|---|
| Terraform-managed resources destroyed | 16 |
| Main resource group exists | False |
| AKS node resource group exists | False |
| Remaining Terraform-managed resources | 0 |

The local Docker Compose environment was restored successfully.

All six core containers were healthy, and all five observability
containers remained running.

The corrected dashboard successfully routed requests to all three
local backend services, which returned the expected HTTP 401 responses
for anonymous requests.

## Limitations

- This was a temporary functional verification environment.
- Single-replica applications and Kafka do not provide production HA.
- Production autoscaling and disruption behavior were not tested.
- IPv6-only DNS environments are not supported by the runtime resolver.
- AWS infrastructure has not been deployed.
- Existing backend container images were reused.
- Image-to-source revision provenance was not independently verified.
- Final Azure billing reconciliation is separate from resource deletion.
- No production availability or disaster recovery SLA is claimed.

## Conclusion

EuroFlow successfully completed real Azure infrastructure provisioning,
container deployment, Kubernetes service discovery, authenticated
distributed workflow execution, and infrastructure destruction.

The platform demonstrated functional cloud deployment portability
between local Docker Compose and Azure Kubernetes Service.
