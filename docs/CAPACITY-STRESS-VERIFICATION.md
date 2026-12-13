# Authenticated Capacity and Stress Verification

Recorded UTC: 2026-12-13T00:55:42.9111379Z

## Measurement methodology

Gateway and authentication preflight requests are measured
separately from steady-state authenticated workload requests.
The original workload latency and failure thresholds remain
unchanged.

Preflight requires zero failed requests and maximum latency
below 10000 milliseconds.

## Verified results

| Profile | Peak VUs | Requests | Requests/s | Failure % | Average ms | P95 ms | P99 ms | Preflight max ms | Gates |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---|
| smoke | 1 | 45 | 2.58 | 0 | 29.02 | 51.01 | 57.82 | 1344.18 | 10/10 PASS |
| load | 20 | 5292 | 39.09 | 0 | 17.51 | 40.57 | 72.76 | 12.61 | 10/10 PASS |
| stress | 100 | 28905 | 159.73 | 0 | 26.03 | 86.96 | 138.20 | 9.38 | 10/10 PASS |

Total authenticated workload requests: 34242

## Evidence integrity

| Profile | Report timestamp | SHA256 |
|---|---|---|
| smoke | 2026-12-13T00:48:36.822Z | BABDDEA69A2EC7BDD4E91B946386676B8F4525E15FB6C4BF39F93AEDB3482746 |
| load | 2026-12-13T00:50:58.497Z | 544618DFD6404EFA499F75A095D9DFF0523C734869F01D68A3C242F8EF0940B3 |
| stress | 2026-12-13T00:54:06.348Z | CBE30F274848EAC443813BE71A56A93B229DFBBC6E8E0F85C565C404D2FB8729 |

## Earlier verification failures

The original smoke test failed aggregate latency thresholds
because startup and workload measurements were combined.
A subsequent execution failed authentication preflight.
Request tagging was corrected and a valid API token obtained.
All three subsequent performance profiles passed.

## Verification boundaries

These results establish local authenticated read-workload
capacity up to 100 concurrent virtual users.

They do not establish maximum saturation capacity, sustained
write throughput, production AWS performance or multi-region
service-level guarantees.
