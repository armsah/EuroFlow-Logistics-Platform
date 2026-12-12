# Disaster Recovery Verification

Verification date: 2026-12-12

## Verified recovery controls

| Control | Observed result |
|---|---|
| PostgreSQL logical backups | Three databases backed up |
| PostgreSQL isolated restoration | Three databases restored |
| Inventory schema restoration | Six tables |
| Orders schema restoration | Six tables |
| Shipments schema restoration | Four tables |
| PostgreSQL backup integrity | All three SHA256 checks passed |
| Kafka persistent volume protection | Three volumes configured with Retain |
| Kafka offline backup | Three broker archives created |
| Kafka restart after backup | Three brokers recovered |
| Kafka metadata quorum | Three voters; zero follower lag |
| Kafka file-level restoration | 1,608 files individually verified |
| Kafka archive restoration duration | 9.93 seconds |
| Local backup encryption | Six DPAPI encryption round-trip checks passed |

## Verification boundaries

Archive restoration duration is not a full service recovery RTO.
Local DPAPI encryption is bound to the Windows user context.
Unencrypted source archives remain access-restricted.
Persistent volume retention does not replace independent backups.
PostgreSQL restoration verified schema consistency, not full row-level
integrity or database role recovery.

Operational Kafka recovery, portable off-site backups, measured RPO,
full service recovery RTO and automated recovery procedures require
separate verification before production readiness can be declared.