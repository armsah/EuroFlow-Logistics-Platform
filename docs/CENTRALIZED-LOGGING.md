# EuroFlow Centralized Structured Logging

## Architecture

    Order / Inventory / Shipment
              |
      OpenTelemetry Java Agent
              |
      OpenTelemetry Collector
         |             |
       Tempo          Loki
         |             |
             Grafana

## Technology

- Spring Boot structured JSON console logging.
- OpenTelemetry Java Agent 2.21.0.
- OpenTelemetry Collector Contrib 0.139.0.
- Grafana Loki 3.5.7.
- Grafana 12.2.1.
- Native OTLP HTTP log ingestion.
- Persistent TSDB v13 filesystem storage.

## Deployment

Initialize Loki storage on fresh installations:

    ./scripts/initialize-loki-storage.ps1

Start the complete platform:

    docker compose -f docker-compose.yml -f docker-compose.override.yml -f docker-compose.observability.yml -f docker-compose.monitoring.yml -f docker-compose.logging.yml up -d --build --wait --wait-timeout 300

Existing PostgreSQL, Kafka, Tempo and Entra ID initialization
requirements remain applicable.

After modifying mounted Collector configuration, recreate
the Collector to ensure the new pipeline becomes active.

## Endpoints

- Loki readiness: http://localhost:3100/ready
- Grafana: http://localhost:3000
- Logging dashboard: http://localhost:3000/d/euroflow-logging

## LogQL

All application logs:

    {service_name=~"euroflow-.*-service"}

Order service logs:

    {service_name="euroflow-order-service"}

Error logs:

    {service_name=~"euroflow-.*-service"} | severity_text="ERROR"

Warning logs:

    {service_name=~"euroflow-.*-service"} | severity_text="WARN"

## Observability

Grafana provisions Prometheus, Tempo and Loki data sources.

The logging dashboard provides four panels covering application
log volume, errors, warnings and centralized log exploration.

Trace identifiers are preserved as structured metadata rather
than indexed stream labels to limit cardinality.

Trace-to-log and log-to-trace links are provisioned in Grafana.
Only records emitted with active trace context can be correlated.

## Security

- Loki host access is bound to loopback.
- Loki runs as a non-root user with dropped capabilities.
- Selected credential-related log attributes are removed.
- Matching bearer-token patterns are redacted before Loki export.
- Hibernate parameter binding logs are disabled.
- Selected structured console fields are excluded.

Filtering is defense in depth, not comprehensive secret detection.
Applications must not log credentials, personal information,
authorization headers or sensitive business payloads.

Collector filtering does not sanitize existing container console logs.

## Retention and resource management

Loki retention is configured for seven days.
Ingestion rates, stream counts and query limits are bounded.
Persistent storage survives container recreation.
Time-based retention does not impose a hard disk quota.

## Validation

    ./scripts/validate-logging.ps1

Validation covers eleven containers, Loki readiness, three
application log streams, Grafana data source health,
correlation configuration and four LogQL dashboard queries.

Synthetic OTLP testing verifies selected sensitive-data
filtering and trace metadata preservation.

## Production limitations

The local deployment is single-instance and not highly available.
Production requires authentication, TLS, network isolation,
object storage, capacity planning and privacy controls.

Infrastructure, PostgreSQL, Kafka and NGINX access logs are
outside the scope of this application logging pipeline.

Configured correlation links and synthetic trace metadata do
not independently establish live bidirectional trace navigation.
