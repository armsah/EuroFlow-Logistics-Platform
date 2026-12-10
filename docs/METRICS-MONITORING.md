# EuroFlow Metrics and Operational Monitoring

## Technology Stack

- Spring Boot Actuator and Micrometer.
- Prometheus 3.7.3.
- Grafana 12.2.1.
- OpenTelemetry and Tempo 2.9.0.

## Architecture

    Order Service ---------+
    Inventory Service -----+--> Prometheus --> Grafana
    Shipment Service ------+                    |
    Tempo -----------------+--------------------+

Prometheus scrapes application metrics every 15 seconds.

## Deployment

Configure GRAFANA_ADMIN_PASSWORD in the ignored local .env file.

For fresh Tempo storage, execute:

    ./scripts/initialize-tempo-storage.ps1

Start the complete platform:

    docker compose -f docker-compose.yml -f docker-compose.override.yml -f docker-compose.observability.yml -f docker-compose.monitoring.yml up -d --build --wait --wait-timeout 300

PostgreSQL databases, Kafka topics and Entra ID configuration
must already be initialized.

## Monitoring Endpoints

| Endpoint | Purpose |
|---|---|
| http://localhost:9090 | Prometheus |
| http://localhost:9090/targets | Scrape targets |
| http://localhost:9090/alerts | Alert status |
| http://localhost:3000 | Grafana |
| http://localhost:3200 | Tempo API |

Grafana requires authentication using the local administrator
credentials configured outside version control.

## Dashboards

Three dashboards containing 24 panels are automatically provisioned.

### Platform Overview

Eight panels covering service availability, HTTP throughput,
HTTP 5xx errors, p95 and p99 latency, response status,
CPU utilization and process uptime.

### JVM and Database

Ten panels covering JVM memory, threads, garbage collection,
HikariCP connections, pool utilization and connection timeouts.

### Kafka Messaging

Six panels covering producer throughput, consumer throughput,
producer errors, retries, client-side consumer lag and latency.

All six Kafka metric families were verified after executing
an authenticated logistics workflow.

Kafka producers initialize lazily. Generate business traffic
before running monitoring validation on a fresh deployment.

Client-side consumer lag is not equivalent to complete
broker-side consumer group lag monitoring.

## Alerting Rules

| Alert | Threshold |
|---|---|
| EuroFlowServiceDown | Scrape failure for 1 minute |
| EuroFlowHighHttpErrorRate | HTTP 5xx above 5% for 5 minutes |
| EuroFlowHighHttpLatency | p95 above 1 second for 5 minutes |
| EuroFlowHighJvmHeapUsage | Heap usage above 85% for 5 minutes |
| EuroFlowDatabasePoolSaturation | Pool usage above 90% for 2 minutes |

Thresholds are demonstration defaults, not production SLOs.

Prometheus evaluates alert conditions locally.
External notifications require Alertmanager integration.

## Security

The observability profile enables a dedicated security filter
chain permitting GET requests to the Prometheus actuator endpoint.

Business API authentication and tenant isolation remain unchanged.

Backend ports are not published to the host.
Metrics are accessible on the shared internal Docker network.

Prometheus and Grafana host ports bind to loopback addresses.
Grafana anonymous access and registration are disabled.

Administrator credentials remain in the ignored local .env file.

## Storage

Prometheus retains metrics for up to seven days, subject to
a configured two-gigabyte retention size.

Prometheus and Grafana use persistent Docker volumes.
Dashboards and data sources are provisioned from version control.

## Validation

    ./scripts/validate-monitoring.ps1

Validation covers:

- Ten running containers.
- Five active Prometheus scrape targets.
- Thirteen required metric families.
- Five healthy alerting rules.
- Three provisioned dashboards and 24 panels.
- Dashboard PromQL query execution.
- Prometheus data source health.
- Tempo connectivity through the Grafana data source proxy.

Tempo connectivity is checked through its search API because
the installed Grafana Tempo plugin does not implement the
generic data source health endpoint.

Prometheus rule tests cover service failure, healthy service
behavior and database connection pool saturation.

## Production Considerations

Additional production controls include:

- Authenticated metrics scraping and TLS.
- Dedicated monitoring network isolation.
- Alertmanager notification routing.
- Broker-side Kafka monitoring.
- PostgreSQL server metrics exporter.
- Business-specific metrics and production SLOs.
- High availability and remote metrics storage.
- Immutable image digests and vulnerability scanning.
- Production capacity planning.

Dashboard queries can legitimately return no data when the
corresponding operation has not occurred.
