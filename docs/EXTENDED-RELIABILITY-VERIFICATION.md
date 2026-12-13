# Extended Reliability Verification

Started: 2026-12-13T00:14:41.2404666Z

Finished: 2026-12-13T00:29:43.2156080Z

Repository revision: 688e48d5c1dec9ee74dcf96a5ff0f438d585e72f

Environment: Local secured Docker runtime.

## Results

| Endpoint | Requests | Failed | Availability | P95 ms | P99 ms | Result |
|---|---:|---:|---:|---:|---:|---|
| /api/v1/orders | 431 | 0 | 100% | 36.22 | 78.91 | PASS |
| /api/v1/inventory | 431 | 0 | 100% | 35.97 | 205.23 | PASS |
| /api/v1/shipments | 431 | 0 | 100% | 32.88 | 108.19 | PASS |

Total authenticated requests: 1293

## Acceptance objectives

- Availability: 99.9 percent.
- P95 latency: 500 milliseconds.
- P99 latency: 1000 milliseconds.
- Observation period: 15 minutes.

## Monitoring verification

- Prometheus configuration validation: PASS.
- Five alert rules validated.
- Prometheus alert unit tests: PASS.

## Verification boundaries

This test establishes short-duration authenticated API reliability.
It does not establish production capacity, saturation limits,
long-term availability or external escalation delivery.
The repository revision does not independently identify
the exact running container image digests.
