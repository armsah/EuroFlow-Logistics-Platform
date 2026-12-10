# Backend Microservice Containerization

## Architecture

Each Spring Boot microservice uses an independent multi-stage
Docker build with a shared Maven reactor build context.

| Service | Image | Port |
|---|---|---:|
| Order | euroflow/order-service:0.1.0 | 8081 |
| Inventory | euroflow/inventory-service:0.1.0 | 8083 |
| Shipment | euroflow/shipment-service:0.1.0 | 8084 |

## Build environment

- Maven 3.9 build image.
- Eclipse Temurin Java 21 JDK.
- Shared event-contracts Maven module.
- BuildKit Maven dependency cache.
- Spring Boot executable JAR packaging.

## Runtime environment

- Eclipse Temurin Java 21 JRE.
- Dedicated non-root user and group.
- Runtime UID and GID: 10001.
- JVM container-aware memory configuration.
- UTF-8 encoding and UTC timezone.
- SIGTERM-based graceful shutdown.
- Direct Java process entrypoint.

## Security

Application credentials are supplied through external runtime
configuration rather than embedded in Docker images.

The Docker build context excludes environment files, private
keys, generated artifacts and development metadata.

Maven and the Java compiler are excluded from runtime images.

## Build commands

From the repository root:

    docker build -f backend/order-service/Dockerfile -t euroflow/order-service:0.1.0 backend

    docker build -f backend/inventory-service/Dockerfile -t euroflow/inventory-service:0.1.0 backend

    docker build -f backend/shipment-service/Dockerfile -t euroflow/shipment-service:0.1.0 backend

## Validation strategy

- Complete Maven reactor regression tests.
- Independent image build validation.
- Java runtime version verification.
- Non-root UID and GID verification.
- Executable JAR presence verification.
- Container port configuration verification.
- Restricted container execution checks.

## Known limitations

- Base images use version-family tags rather than immutable digests.
- Full application startup requires external service configuration.
- PostgreSQL and Kafka container integration is handled separately.
- Application health checks are configured during orchestration.
- Container vulnerability scanning is handled by DevSecOps quality gates.
- Restricted execution checks do not establish application-level
  compatibility with a read-only filesystem.

## Verified results

| Quality gate | Result |
|---|---|
| Maven reactor | BUILD SUCCESS |
| Backend tests | 568/568 passed |
| Test reports | 45 |
| Failures, errors and skipped tests | 0 |
| Docker image builds | 3/3 passed |
| Java runtime | Eclipse Temurin 21.0.13.1 LTS |
| Container architecture | Linux/amd64 |
| Runtime UID/GID | 10001/10001 |
| Runtime artifact validation | Passed |
| Restricted execution validation | Passed |

## Container image baseline

| Service | Inspected image size |
|---|---:|
| Order | 169.94 MiB |
| Inventory | 169.92 MiB |
| Shipment | 169.91 MiB |

Docker Desktop reported approximately 573 MB per image
using its image storage accounting.

## Build performance

- Maven reactor verification: 3 minutes 16 seconds.
- Initial Order Service image build: 368.9 seconds.
- Inventory Service image build: 12.4 seconds.
- Shipment Service image build: 10.9 seconds.
- Total container build duration: approximately 6 minutes 35 seconds.

BuildKit reused shared image layers and Maven dependencies
across the three microservice builds.
