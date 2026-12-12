# Automated PostgreSQL Recovery Verification

Verification timestamp: 2026-12-12T23:58:22.6966805Z

Environment: kind-euroflow-ha-fresh

## Recovery results

| Database | Tables verified | Backup bytes | Recovery seconds | Result |
|---|---:|---:|---:|---|
| euroflow_orders | 6 | 18776 | 1.86 | PASS |
| euroflow_inventory | 6 | 17298 | 2.07 | PASS |
| euroflow_shipments | 4 | 13537 | 1.98 | PASS |

Total test duration: 8.67 seconds.

## Verified controls

- Automated logical database backup.
- Binary-safe backup transfer on Windows.
- Isolated PostgreSQL restoration.
- Source and restored table row-count comparison.
- SHA-256 archive integrity verification.
- Temporary restoration container cleanup.
- Restricted local backup directory permissions.
- Flyway TLS hostname and certificate verification.
- All nine existing Flyway migrations validated.
- Dedicated migration identities preserved.

## Verification boundaries

Row-count equality does not establish full row-content equality.
Database ownership and privileges are excluded from this restore test.
The measured duration is not a full-platform recovery-time objective.
Cross-database point-in-time consistency and independent offsite recovery remain unverified.
Backup archives and credentials must remain outside Git.
