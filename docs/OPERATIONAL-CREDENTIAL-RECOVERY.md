# Operational Credential Recovery Verification

Verified at: 2026-12-13T02:47:19.6389075Z

## Verified results

| Control | Result |
|---|---|
| Independently restored credential files | 46/46 PASS |
| Kafka recovered client authentication | 5/5 PASS |
| PostgreSQL recovered authentication | 7/7 PASS |
| Total recovered client identities | 12/12 PASS |
| PostgreSQL cross-database access denials | 12/12 PASS |
| PostgreSQL TLS hostname verification | PASS |
| PostgreSQL negotiated TLS version | TLS 1.3 |
| Kafka administrator topic metadata access | PASS |
| Kafka restricted identity metadata requests | 4 denied |

## Evidence

Kafka authentication evidence SHA256:

69D52E403B737D1F9A1C45A15F13A6BA15559D66CA413F710334935101E6136A

PostgreSQL authentication evidence SHA256:

8686EE5DF0B3119789F6DE686249D51140D1ED605507BB654451D811C9865559

## Verification boundaries

All recovered client identities authenticated successfully.

The four restricted Kafka topic metadata requests returned
authorization errors rather than authentication errors.

Successful authorized application operations using the
recovered Kafka credentials remain separately unverified.

No Kafka ACLs were broadened to obtain authentication results.

Coordinated application recovery and production recovery
objectives remain separate verification gates.