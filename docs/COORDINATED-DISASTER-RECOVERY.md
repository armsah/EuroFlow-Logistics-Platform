# Coordinated Disaster Recovery Verification

Result: PASS - coordinated data recovery and application startup

## Verified controls

- Three Kafka brokers restored.
- Three authenticated controller voters.
- Sixteen application topics restored.
- Historical Kafka message recovered over TLS/SCRAM.
- Three PostgreSQL databases restored.
- Sixteen database tables verified.
- Exact database row-count comparisons passed.
- Recovered runtime credentials authenticated.
- PostgreSQL TLS hostname verification passed.
- Three application services restored and healthy.
- Isolated recovery network.
- No changes to active application deployments.

Coordinated data recovery duration: 79.56 seconds.

## Evidence

Data recovery SHA256: CB0ECEC512B20864DB2FC7F942BC47E1C889C740FE207FCD47C7EA49EADE35A5

Application recovery SHA256: 32081E14332EC0D3FD2B15D4D2D9C76B953ADDB3F8EAE5DDD30AE72D6D3B931C

## Verification boundaries

Application startup and health verification are established.

An authenticated business transaction across the restored
services has not yet been verified.

JWT configuration was obtained from the existing verification
cluster. The recovery therefore does not demonstrate complete
independence from that cluster.

The test used verified local data archives and independently
recovered credential files.

Production recovery objectives and coordinated recovery from
a transactionally consistent cross-system snapshot remain
outside the demonstrated scope.