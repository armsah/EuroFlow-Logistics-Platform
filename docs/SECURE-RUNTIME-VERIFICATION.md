# Secure Runtime and Resilience Verification

Verification date: 2026-12-12

## PostgreSQL security

- Separate runtime identity for each backend service.
- SCRAM-SHA-256 network authentication.
- All 12 network authentication and isolation tests passed.
- Cross-database access rejected.
- Incorrect passwords rejected.
- All three runtime DDL rejection tests passed.
- Flyway migration history protected against runtime writes.
- All three applications verified using restricted identities.
- Restricted identities retained after recovery.
- Runtime credentials stored outside the repository.

## Combined secure resilience

The authenticated logistics lifecycle was verified using
restricted PostgreSQL identities and three-node secured Kafka.

| Scenario | Recovery seconds | Result |
|---|---:|---|
| Order service interruption | 38.81 | PASS |
| Inventory service interruption | 38.31 | PASS |
| Shipment service interruption | 37.67 | PASS |
| PostgreSQL outage | 11.88 | PASS |
| Kafka outage and outbox recovery | 31.01 | PASS |
| Recovered order fulfillment | 3.73 | PASS |

All six scenarios passed.

Orders persisted during the complete Kafka outage.
Shipment creation resumed after broker recovery.
Recovered order fulfillment completed successfully.
All application containers returned to healthy status.

## Reproduction

Run scripts/validate-resilience-secure.ps1 with the
required environment variables and authorized API token.

## Verification boundaries

These results demonstrate local operational resilience.
They do not establish production availability guarantees
or a complete platform disaster-recovery RTO or RPO.

The restricted runtime overlay requires migrated databases.
Dedicated migration automation, managed credential rotation,
PostgreSQL transport encryption and local authentication
hardening remain separate implementation requirements.

Live cloud deployment is outside this verification.