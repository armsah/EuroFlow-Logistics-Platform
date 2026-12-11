# EuroFlow — Cloud-Native Logistics Platform

An event-driven logistics platform implementing distributed order
management, inventory reservation and shipment fulfillment using
Java, Spring Boot, Angular, PostgreSQL and Apache Kafka.

## Project Overview

EuroFlow demonstrates the engineering of independently deployable
microservices, asynchronous business workflows, secure multi-tenant
APIs, infrastructure as code, automated quality gates and operational
observability.

## Core Capabilities

- Order lifecycle management.
- Inventory reservation and compensation.
- Shipment creation and fulfillment.
- Shipment failure and retry workflows.
- Transactional outbox and idempotent consumers.
- Saga-based distributed business coordination.
- Microsoft Entra ID authentication and authorization.
- Tenant-scoped data access.
- Angular logistics dashboard.
- Distributed tracing, monitoring and centralized logging.

## Technology Stack

| Layer | Technologies |
|---|---|
| Backend | Java 21, Spring Boot, Spring Security, JPA |
| Frontend | Angular, TypeScript, CSS |
| Persistence | PostgreSQL, Flyway |
| Messaging | Apache Kafka |
| Identity | Microsoft Entra ID, OAuth 2.0, OIDC, JWT |
| Containers | Docker, Docker Compose |
| Orchestration | Kubernetes, Helm, Kustomize |
| Infrastructure | Terraform, Azure AKS, AWS EKS |
| CI/CD | GitLab CI/CD |
| Observability | OpenTelemetry, Prometheus, Grafana, Tempo, Loki |
| Testing | JUnit, Mockito, Testcontainers, Playwright, k6 |
| Quality and security | Checkstyle, JaCoCo, SonarQube, Gitleaks, Trivy, OWASP |

## Architecture

~~~mermaid
flowchart TD
    User[User] --> Dashboard[Angular Dashboard]
    Dashboard --> Proxy[Nginx]
    Proxy --> Order[Order Service]
    Proxy --> Inventory[Inventory Service]
    Proxy --> Shipment[Shipment Service]
    Order --> OrdersDB[(Orders)]
    Inventory --> InventoryDB[(Inventory)]
    Shipment --> ShipmentsDB[(Shipments)]
    Order <--> Kafka[Apache Kafka]
    Inventory <--> Kafka
    Shipment <--> Kafka
~~~

See [Architecture Overview](docs/ARCHITECTURE-OVERVIEW.md).

## Repository Structure

~~~text
backend/
  event-contracts/
  order-service/
  inventory-service/
  shipment-service/
frontend/
  euroflow-dashboard/
infra/
  helm/
  kubernetes/
  terraform/
    azure/
    aws/
scripts/
tests/
docs/
.gitlab/
~~~

## Local Development

### Prerequisites

- Java 21
- Maven
- Node.js 24 and npm
- Docker and Docker Compose
- PowerShell
- Microsoft Entra application configuration

### Configure the Environment

Copy .env.example to .env and supply the required local configuration.

Never commit real credentials.

Follow the [Docker Compose Guide](docs/DOCKER-COMPOSE.md) for the
complete startup sequence, Kafka topic initialization and authentication
configuration.

### Backend Verification

~~~powershell
mvn -B -f backend/pom.xml clean verify
~~~

### Frontend Verification

~~~powershell
Set-Location frontend/euroflow-dashboard
npm ci
npm run typecheck
npm run lint
npm run test:ci
npm run build:production
~~~

### Security Verification

~~~powershell
.\scripts\validate-security-policy.ps1
.\scripts\validate-security.ps1 -Full
~~~

OWASP Dependency-Check additionally requires a valid NVD API key.

## Recorded Verification Results

| Metric | Recorded result |
|---|---|
| Backend automated tests | 596 passed |
| Backend test failures | 0 |
| Aggregate backend line coverage | 87.88% |
| Minimum module coverage threshold | 80% |
| Azure public E2E tests | 20 passed |
| Azure authenticated E2E tests | 2 passed |
| Controlled resilience scenarios | 6 passed |
| Application image Trivy scans | 4 passed |
| Sanitized Git history scan | 0 detected findings |
| Azure AKS deployment | Live verified |
| AWS EKS deployment | Not live verified |
| Complete remote GitLab pipeline | Pending verification |
| OWASP Dependency-Check | Blocked by NVD authentication |

These are recorded verification results, not a guarantee that every
gate has passed against the final release revision.

## Cloud Deployment

### Microsoft Azure

The platform was deployed to a temporary AKS environment with ACR,
private PostgreSQL and Kafka-backed distributed workflows.

Public and authenticated system tests passed.

The temporary infrastructure was subsequently destroyed.

See [Azure Deployment Verification](docs/AZURE-DEPLOYMENT-VERIFICATION.md).

### Amazon Web Services

Terraform infrastructure and deployment automation are provided for
EKS, ECR, RDS and supporting networking.

AWS resources have not been provisioned during project verification.

See:

- [AWS Deployment Guide](docs/AWS-DEPLOYMENT-GUIDE.md)
- [AWS Cost Considerations](docs/AWS-COST-CONSIDERATIONS.md)

## Documentation

| Subject | Reference |
|---|---|
| Architecture | [Overview](docs/ARCHITECTURE-OVERVIEW.md) |
| Docker | [Compose](docs/DOCKER-COMPOSE.md) |
| Kubernetes | [Deployment](docs/KUBERNETES.md) |
| Helm | [Application packaging](docs/HELM.md) |
| Terraform | [Infrastructure](docs/TERRAFORM.md) |
| CI/CD | [GitLab pipeline](docs/GITLAB-CICD.md) |
| CI verification | [Release verification](docs/GITLAB-RELEASE-VERIFICATION.md) |
| Security | [DevSecOps](docs/DEVSECOPS.md) |
| OWASP status | [Dependency verification](docs/DEPENDENCY-CHECK-STATUS.md) |
| Quality | [Code quality](docs/CODE-QUALITY.md) |
| E2E | [System testing](docs/END-TO-END-TESTING.md) |
| Performance | [Results](docs/PERFORMANCE-RESULTS.md) |
| Resilience | [Results](docs/RESILIENCE-RESULTS.md) |
| Tracing | [Distributed tracing](docs/DISTRIBUTED-TRACING.md) |
| Metrics | [Monitoring](docs/METRICS-MONITORING.md) |
| Logging | [Centralized logging](docs/CENTRALIZED-LOGGING.md) |
| Requirements | [Traceability](docs/REQUIREMENTS-TRACEABILITY.md) |
| Readiness | [Production assessment](docs/PRODUCTION-READINESS.md) |

## Project Status

Engineering portfolio and cloud-native verification platform.

The application has undergone local integration, security, resilience
and live Azure deployment verification.

Outstanding verification and production requirements are explicitly
documented rather than represented as completed.

## Author

GitHub: armsah
