# Live Monitoring Verification

Verified UTC: 2026-12-13T00:41:57.1672408Z

## Root cause and correction

The secured Docker runtime activated only the postgres profile.
The metrics security configuration required observability.
The secured Compose override now activates both profiles.

## Live Prometheus targets

| Target | Health |
|---|---|
| euroflow-inventory-service | up |
| euroflow-order-service | up |
| euroflow-shipment-service | up |

## Alert evaluation

| Alert | State | Health |
|---|---|---|
| EuroFlowServiceDown | inactive | ok |
| EuroFlowHighHttpErrorRate | inactive | ok |
| EuroFlowHighHttpLatency | inactive | ok |
| EuroFlowHighJvmHeapUsage | inactive | ok |
| EuroFlowDatabasePoolSaturation | inactive | ok |

## Security verification

- All three unauthenticated business API requests returned HTTP 401.
- No backend service published host ports.
- The service-down alert recovered after metrics collection resumed.

| Dashboard route | HTTP status | Metrics exposure check |
|---|---:|---|
| /actuator/prometheus | 200 | PASS |
| /api/actuator/prometheus | 404 | PASS |
| /api/v1/actuator/prometheus | 404 | PASS |

## Verification boundaries

External notification delivery and production monitoring
network isolation require separate verification.
