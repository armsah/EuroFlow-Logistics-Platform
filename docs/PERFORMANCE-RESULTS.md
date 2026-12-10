# EuroFlow Performance Benchmark Results

Recorded: 2026-12-10 23:56:42 +02:00

## Test environment

- Operating system: Microsoft Windows NT 10.0.26300.0
- Logical processors: 8
- Deployment: local Docker Compose
- Load generator: Grafana k6 1.5.0
- Authentication: Microsoft Entra API access token
- Workload: concurrent authenticated REST API list requests
- Baseline application revision: 110f5c5

## Measured results

| Profile | Peak VUs | Requests | RPS | Average ms | P95 ms | P99 ms | Errors % | Result |
|---|---:|---:|---:|---:|---:|---:|---:|---|
| smoke | 1 | 49 | 3.01 | 42.89 | 147.57 | 291.34 | 0 | PASS |
| load | 20 | 5269 | 39.00 | 22.46 | 55.14 | 92.16 | 0 | PASS |
| stress | 100 | 28453 | 157.56 | 42.10 | 133.87 | 276.24 | 0 | PASS |

## Per-service P95 latency

| Profile | Orders ms | Inventory ms | Shipments ms |
|---|---:|---:|---:|
| smoke | 43.45 | 48.27 | 47.13 |
| load | 53.42 | 55.80 | 55.49 |
| stress | 136.03 | 132.50 | 134.67 |

## Interpretation

All configured performance thresholds passed.

These results represent a local, authenticated, read-only workload.
They are not production capacity guarantees or cloud benchmarks.
Virtual users issue three parallel requests per iteration with a
one-second pacing interval.

Write throughput, sustained endurance, database saturation and
maximum system capacity require separate testing.

The benchmark uses existing development data and local container
images. Image-to-source revision equivalence is not independently
verified by this benchmark.
