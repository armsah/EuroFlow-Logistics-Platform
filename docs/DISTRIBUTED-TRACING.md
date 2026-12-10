# EuroFlow Distributed Tracing

## Overview

EuroFlow uses OpenTelemetry to observe synchronous HTTP requests,
database operations and asynchronous Kafka message processing.

## Technology Stack

| Component | Version |
|---|---|
| OpenTelemetry Java Agent | 2.21.0 |
| OpenTelemetry Collector Contrib | 0.139.0 |
| Grafana Tempo | 2.9.0 |
| Java | 21 |
| Trace propagation | W3C Trace Context |
| Telemetry transport | OTLP HTTP/Protobuf |

## Architecture

    Angular Dashboard
           |
       NGINX Gateway
           |
    +------+------+------+
    |             |      |
    Order     Inventory  Shipment
    Service   Service    Service
    |             |      |
    +------+------+------+
           |
    OpenTelemetry Collector
           |
       Grafana Tempo

The backend services communicate asynchronously through Apache Kafka
and persist business data in PostgreSQL.

## Instrumentation

The OpenTelemetry Java agent provides automatic instrumentation for:

- HTTP server requests.
- JDBC database operations.
- Kafka producer operations.
- Spring application execution.
- Logback trace context integration.

A shared ConsumerTracing utility explicitly extracts W3C trace context
from Kafka message headers and creates consumer processing spans.

All five Kafka event listeners use this utility.

The utility preserves existing transaction boundaries, exception
propagation, retry handling and business processing behavior.

## Context Propagation

Kafka producers inject traceparent headers into published records.

Consumers extract traceparent and tracestate headers and establish
the corresponding remote parent context.

Live validation demonstrated 12 producer-consumer parent-child
relationships across five distinct traces, covering:

- Order to Inventory.
- Inventory to Order.
- Inventory to Shipment.
- Shipment to Order.
- Shipment to Inventory.

Transactional outbox relays execute asynchronously. The original HTTP
trace context is not currently persisted in the outbox.

Consequently, a complete business workflow can contain multiple
distributed traces. Business correlation identifiers remain separate
from OpenTelemetry trace identifiers.

## Local Deployment

Initialize the Tempo storage volume before starting the observability
stack for the first time:

    ./scripts/initialize-tempo-storage.ps1

Start the complete platform:

    docker compose -f docker-compose.yml -f docker-compose.override.yml -f docker-compose.observability.yml up -d --build --wait --wait-timeout 300

The existing PostgreSQL databases, Kafka topics and Entra ID
configuration must already be initialized.

## Local Endpoints

| Endpoint | Purpose |
|---|---|
| http://localhost:3200/ready | Tempo readiness |
| http://localhost:13133/ | Collector health |
| http://localhost:3200/api/search | TraceQL search |
| http://localhost:3200/api/traces/{traceId} | Trace retrieval |

## Automated Validation

    ./scripts/validate-observability.ps1

The validation script checks:

- Compose configuration.
- Eight running platform containers.
- Container health where configured.
- Collector and Tempo readiness.
- HTTP authentication enforcement.
- W3C HTTP trace propagation for all three backend services.

Kafka propagation is additionally verified through an authenticated
business workflow and inspection of producer-consumer span relationships.

## Example TraceQL Queries

HTTP requests:

    { span.http.request.method != nil }

Database operations:

    { span.db.system != nil }

Kafka operations:

    { span.messaging.system = "kafka" }

Kafka producer and consumer processing in the same trace:

    { span.messaging.system = "kafka" && span:kind = producer } && { span.messaging.system = "kafka" && span:kind = consumer }

## Security and Resource Management

- Backend containers run as non-root users.
- Tempo runs with UID and GID 10001.
- Storage initialization uses a temporary privileged-user helper.
- Runtime Linux capabilities are dropped.
- Observability endpoints bind to the local loopback interface.
- HTTP authorization headers are not explicitly captured.
- JDBC statement sanitization is enabled.
- Consumer tracing does not capture message payloads.
- Collector memory limits, batching and bounded queues are configured.
- Local trace retention is 48 hours.
- Local root trace sampling is configured at 100 percent.

## Testing

ConsumerTracing unit tests cover valid, absent and malformed trace
headers, exception preservation and context restoration.

Live trace inspection verifies actual cross-service span relationships.

## Limitations

This configuration is intended for local development and demonstration.

Production deployment requires additional controls:

- Authenticated and encrypted telemetry transport.
- Trace storage access control.
- Durable trace context across transactional outbox boundaries.
- Production sampling and retention policies.
- High availability and scalable trace storage.
- Immutable image digests and Java agent checksum verification.
- Browser-side tracing.
- Automated SDK-level exported span assertions.

The current implementation verifies Kafka transport-level distributed
tracing without claiming a single continuous trace across the entire
business workflow.
