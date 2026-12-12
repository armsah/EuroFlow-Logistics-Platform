# Kubernetes HA and Database Security Verification

## Kafka high availability

Fresh four-node Kind cluster verification demonstrated:

- Three Kafka brokers on independent workers.
- Three-member KRaft controller quorum.
- Replication factor 3 and minimum ISR 2.
- Controller failover from broker 1 to broker 2.
- Sustained worker outage and controller failover from
  broker 2 to broker 3.
- Authenticated production and consumption during outage.
- Message retention following worker recovery.
- Restoration of all three in-sync replicas.
- Zero final controller follower lag in the controller test.
- Unauthorized topic production rejection.
- Unauthenticated connection rejection.
- Persistent volume retention.
- Preservation of the original Kafka cluster.

## PostgreSQL security

Independent PostgreSQL verification demonstrated:

- SCRAM-SHA-256 local and network authentication.
- Rejection of invalid local and network passwords.
- Three isolated application databases.
- Three dedicated migration identities.
- Three restricted runtime identities.
- Eighteen successful database privilege matrix checks.
- Six restricted SCRAM-authenticated roles.
- Nine successful Flyway migrations.
- Dedicated migration identity execution.
- Runtime Flyway metadata write restrictions.
- Runtime schema creation restrictions.
- Persistent volume retention.
- Deployment readiness following worker recovery.

## Verification boundaries

The PostgreSQL deployment is a single-instance local
verification deployment, not a production HA database.

Full Kubernetes application workflow integration,
PostgreSQL TLS, managed credential rotation, portable
offsite recovery and cloud deployment integration require
additional verification.

No paid cloud infrastructure was provisioned.

## Kubernetes backend integration

All three backend services were successfully deployed
against the independently provisioned PostgreSQL database
and secured three-broker Kafka cluster.

| Verification | Result |
|---|---|
| Order service readiness | PASS |
| Inventory service readiness | PASS |
| Shipment service readiness | PASS |
| Dedicated PostgreSQL runtime identities | 3/3 |
| Order consumer group | Stable, 2 members |
| Inventory consumer group | Stable, 2 members |
| Shipment consumer group | Stable, 1 member |
| Kafka broker readiness | 3/3 |
| PostgreSQL readiness | PASS |
| Persistent volume binding | 4/4 |
| Backend container restarts | 0 |

Reusable application manifests preserve per-service
PostgreSQL and Kafka credential references without
embedding credential values.

This verifies backend startup, database connectivity
and authenticated Kafka consumer participation.
A complete authenticated Kubernetes business transaction
and production cloud deployment remain separate tests.
