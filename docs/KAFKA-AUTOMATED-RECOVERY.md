# Automated Kafka Backup and Restoration

Verification timestamp: 2026-12-13T00:01:32.5954836Z

## Verified results

| Control | Result |
|---|---|
| Kafka broker backups | 3/3 |
| Persistent volume retention | PASS |
| Broker restart | PASS |
| Controller quorum recovery | PASS |
| Archive SHA-256 integrity | PASS |
| Isolated archive restoration | PASS |
| Restored files verified | 1604 |
| Backup and restart duration | 43.97 seconds |
| Archive restoration duration | 3.42 seconds |

## Automation

- scripts/Backup-KafkaKubernetes.ps1
- scripts/Restore-VerifyKafkaBackup.ps1
- scripts/Protect-DisasterRecoveryBackups.ps1

## Verification boundaries

The automated backup uses an offline Kafka snapshot.
The automated restoration verifies archive file integrity
using independent temporary Docker volumes.

Operational Kafka recovery was previously verified separately.

This test does not establish a production recovery-time
objective, independent offsite recovery, credential recovery,
or cross-system point-in-time consistency.

Backup archives and credentials remain outside Git.