# Independent Offsite Backup Verification

## Verification result

PASS - encrypted offsite backup retrieval and decryption.

## Verified controls

| Control | Result |
|---|---|
| Azure Blob Storage | PASS |
| Microsoft Entra RBAC authentication | PASS |
| Anonymous blob access disabled | PASS |
| Shared-key authentication disabled | PASS |
| HTTPS-only transport | PASS |
| Minimum TLS 1.2 | PASS |
| Blob versioning | PASS |
| Blob and container soft deletion | PASS |
| Encrypted archives uploaded | 12 |
| Encrypted archives independently retrieved | 12 |
| Ciphertext SHA256 integrity | 12/12 PASS |
| AES256 decryption | 12/12 PASS |
| Recovered plaintext SHA256 integrity | 12/12 PASS |

## Recovery coverage

- Six PostgreSQL database backup archives.
- Six Kafka broker storage backup archives.
- Docker and Kubernetes recovery environments.
- Independent storage outside the original workstation.
- No plaintext database or Kafka backup uploaded.

## Evidence

Retrieval verification timestamp: 2026-12-13T01:57:38.1268857Z

Decryption verification timestamp: 2026-12-13T02:03:50.6019893Z

Total encrypted bytes: 1017121

Retrieval report SHA256:

8698F038D31B25785D0E0867B67F2AF64C5966AFC9910AB96CC9BA9D526F1F14

Decryption report SHA256:

E823FB62C9769AEECA53839DBBCA5F5D26CDF1CB8D0122AF3BAD2A5126F2293B

The original verification reports are retained outside Git
in the protected operational evidence directory.

## Remaining verification boundaries

- Independent credential restoration and operational use.
- Coordinated application, database and messaging recovery.
- Production recovery-time and recovery-point objectives.
- Azure regional disaster resilience is not established by LRS.
- Independent recovery of the encryption passphrases requires
  a separately maintained secure recovery mechanism.

This verification supplements the existing Milestone 5
local disaster-recovery and reliability evidence.