# EuroFlow Docker Compose Deployment

## Architecture

The local platform consists of six containers.

| Service | Internal port | Responsibility |
|---|---:|---|
| Dashboard | 8080 | Angular and NGINX API gateway |
| Order Service | 8081 | Order management and saga coordination |
| Inventory Service | 8083 | Inventory and stock reservations |
| Shipment Service | 8084 | Shipment lifecycle management |
| PostgreSQL | 5432 | Persistent relational storage |
| Kafka | 29092 | Distributed event transport |

The dashboard is available at http://localhost:4200 by default.

Application APIs are accessed through the same-origin NGINX
reverse proxy. Backend application ports are not published
directly to the host.

PostgreSQL and Kafka retain their existing local development
port mappings and persistent volumes.

## Configuration

Copy .env.example to .env and supply the required configuration.

Microsoft Entra ID requires the tenant identifier, SPA client
identifier, API client identifier, JWT issuer, JWKS endpoint
and expected token audience.

The SPA redirect URI must match the dashboard origin.

The .env file must remain excluded from version control.

## Deployment

Build application images:

    docker compose build

Start the complete platform:

    docker compose up -d --wait --wait-timeout 300

Inspect services:

    docker compose ps

Validate platform health:

    powershell -ExecutionPolicy Bypass -File scripts/validate-compose.ps1

Inspect resource utilization:

    docker stats --no-stream

Inspect logs:

    docker compose logs --tail 100

Restart application services:

    docker compose restart order-service inventory-service shipment-service dashboard

Stop services while preserving containers and volumes:

    docker compose stop

Remove containers while preserving named volumes:

    docker compose down

Do not use docker compose down -v unless permanent data
deletion is explicitly intended.

## Security controls

Application containers use dedicated non-root users.

Additional controls include:

- Read-only root filesystems.
- Temporary writable filesystems.
- Linux capability removal.
- No-new-privileges enforcement.
- CPU, memory and process limits.
- Bounded container log retention.
- JWT authentication and tenant isolation.
- Runtime authentication configuration.
- No directly published backend application ports.

## Startup dependencies

Backend services wait for healthy PostgreSQL and Kafka containers.

The dashboard waits for all three backend services to become healthy.

Spring Boot Actuator endpoints provide backend health checks.

NGINX provides the dashboard health endpoint.

## Persistent storage

PostgreSQL stores separate databases for orders, inventory
and shipments.

Flyway manages schema migrations.

Kafka retains event data in its existing persistent volume.

Transactional outbox and inbox tables support reliable event
processing and duplicate-event protection.

## Integration validation

The validation procedure covers:

- Docker Compose configuration.
- Six-container health verification.
- Application container security controls.
- Kafka topic availability.
- Flyway migration status.
- SPA route handling.
- Reverse proxy connectivity.
- Unauthenticated API rejection.
- Runtime authentication configuration.
- Authenticated order-to-delivery workflow.
- Inventory reservation and consumption.
- Application restart and data persistence.

## Known limitations

This configuration is intended for local integration and
development validation, not a highly available production cluster.

PostgreSQL and Kafka use single-node deployments.

Kafka uses plaintext communication within the local network.

Production TLS, secret management, infrastructure redundancy,
centralized observability and deployment-specific resource
sizing are handled separately.

Container image vulnerability scanning and immutable digest
pinning remain part of the DevSecOps implementation.
