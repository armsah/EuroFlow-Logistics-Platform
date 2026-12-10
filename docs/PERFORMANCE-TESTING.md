# EuroFlow Performance and Load Testing

## Technology

- Grafana k6
- JavaScript
- Docker
- Microsoft Entra ID
- REST API performance testing
- GitLab CI

## Performance profiles

| Profile | Peak virtual users | Scheduled duration |
|---|---:|---:|
| Smoke | 1 | 15 seconds |
| Load | 20 | 135 seconds |
| Stress | 100 | 180 seconds |

## Performance thresholds

| Metric | Smoke and load | Stress |
|---|---:|---:|
| HTTP failure rate | Below 1% | Below 5% |
| HTTP P95 latency | Below 500 ms | Below 2000 ms |
| HTTP P99 latency | Below 1000 ms | Below 5000 ms |
| Successful checks | Above 99% | Above 95% |
| Per-service P95 | Below 500 ms | Below 2000 ms |

These are initial engineering acceptance thresholds, not
externally agreed production service-level objectives.

## Tested endpoints

- GET /api/v1/orders
- GET /api/v1/inventory
- GET /api/v1/shipments

Each virtual user issues three parallel authenticated requests
followed by a one-second pacing interval.

The setup phase validates gateway readiness and authenticated
access to all three microservices.

## Local execution

Start the application:

    docker compose --profile postgres up -d --wait

Execute all performance profiles:

    ./scripts/validate-performance.ps1 -Profile all

Execute individual profiles:

    ./scripts/validate-performance.ps1 -Profile smoke
    ./scripts/validate-performance.ps1 -Profile load
    ./scripts/validate-performance.ps1 -Profile stress

A valid Microsoft Entra API access token is required.

The token is supplied through a temporary environment variable
and removed after execution.

## Collected metrics

- HTTP request count
- Requests per second
- Average response latency
- Median response latency
- P90, P95 and P99 response latency
- HTTP failure rate
- Per-service latency
- Successful and failed logistics requests
- Completed iterations
- Virtual user count
- Threshold results

## Reports

Raw JSON and text summaries are generated under:

    performance-reports/

Generated reports are excluded from Git.

Measured benchmark results are documented separately in
PERFORMANCE-RESULTS.md.

## GitLab CI

The performance:load job runs during the scan stage on the
default branch and tag pipelines.

Required CI/CD variables:

- K6_BASE_URL: reachable dedicated performance environment
- K6_ACCESS_TOKEN: valid masked API access token

Token provisioning and renewal must be handled securely
outside the repository.

The job fails when authentication, execution or configured
performance thresholds fail.

## Limitations

Performance tests use authenticated read-only requests.

The workload does not benchmark order creation, Kafka event
throughput, concurrent inventory mutations or shipment writes.

The stress profile evaluates behavior up to 100 virtual users.
It does not establish the maximum breaking point.

Local benchmark results are not production capacity guarantees.

CI targets an externally configured test environment rather
than deploying the application revision under test.

Actual remote GitLab execution remains unverified.
