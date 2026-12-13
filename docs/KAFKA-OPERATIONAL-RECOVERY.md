# Kafka Operational Disaster Recovery

Verification timestamp: 2026-12-13T00:07:18.4776877Z

| Control | Result |
|---|---|
| Independent restored brokers | 3/3 |
| Controller voters | 3 |
| Maximum follower lag | 0 |
| Application topics restored | 16 |
| Historical message recovery | PASS |
| TLS/SCRAM authentication | PASS |
| Recovery duration | 58.62 seconds |

## Automation

Run scripts/Restore-KafkaOperational.ps1.

The procedure uses independent Docker volumes and an
isolated internal network. Existing deployments and
persistent volumes are not modified.

## Verification boundaries

Recovery requires the original cluster credentials.
Independent credential recovery and offsite restoration
are not established by this test.

Topic replication configuration is verified, but complete
partition-level data equality is not established.

The measured duration is specific to the local Kafka
recovery test, not a production platform-wide RTO.