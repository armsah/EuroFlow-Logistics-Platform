# PostgreSQL TLS Verification

## Verified environment

Local four-node Kubernetes cluster: kind-euroflow-ha-fresh.

## Results

| Security control | Result |
|---|---|
| Independent PostgreSQL certificate authority | Implemented |
| Server certificate hostname validation | PASS |
| JDBC sslmode=verify-full | All three services |
| Minimum TLS protocol | TLS 1.2 |
| Negotiated protocol | TLS 1.3 |
| Negotiated cipher | TLS_AES_256_GCM_SHA384 |
| Observed encrypted runtime connections | 6 |
| Verified TLS database connection | PASS |
| Plaintext network connection rejection | PASS |
| Invalid password rejection over TLS | PASS |
| SCRAM-SHA-256 authentication | Preserved |
| Backend deployment readiness | 3/3 |
| Persistent volume binding | 4/4 |

Private keys and credential values remain outside Git.

The PostgreSQL TLS deployment manifest is a replacement
for the existing PostgreSQL Deployment, not a second
database instance.

The existing Service and persistent volume claim must
be retained.

The verification applies to local Kubernetes.
Docker Compose and production cloud TLS integration,
certificate rotation and managed secret storage
require separate implementation or verification.