# Kafka HA Fresh-Cluster Verification

## Verification scope

A separate four-node Kind Kubernetes cluster was created to
verify fresh Kafka HA provisioning without modifying the
existing operational Kafka cluster.

## Verified results

| Control | Result |
|---|---|
| Kubernetes nodes | 4 Ready |
| Kafka brokers | 3 Ready on separate workers |
| Kafka version | 4.1.1 |
| Controller architecture | Three-node KRaft quorum |
| Broker authentication | SCRAM-SHA-512 |
| Client transport encryption | TLS |
| Controller transport security | Mutual TLS |
| Broker certificate isolation | Verified |
| Application ACL provisioning | Verified |
| Application topics including DLTs | 16 |
| Verification topics | 1 |
| Topic partitions | 51 |
| Replication factor | 3 |
| Minimum in-sync replicas | 2 |
| Final in-sync partition replicas | 153 |
| Runtime broker Secrets | 3 |
| Client Secrets | 5 |
| Bootstrap Kubernetes Secrets remaining | 0 |
| Persistent volume claims | 3 Bound |
| Persistent volume reclaim policy | Retain |
| Maximum controller follower lag | 0 |
| Original cluster availability | 3 of 3 brokers |

## Provisioning verification

The manifest generator passed strict schema validation for
all six supported platform and credential-mode combinations:

- Local bootstrap and runtime.
- AWS bootstrap and runtime.
- Azure bootstrap and runtime.

All 48 generated Kubernetes resources passed validation
without errors, invalid resources or skipped resources.

Fresh local provisioning subsequently verified independent
TLS certificates, SCRAM initialization, persistent storage,
broker startup, topic creation and least-privilege ACLs.

## Runtime credential transition

Each broker was transitioned individually from bootstrap
credentials to its dedicated runtime Secret.

Full partition replication was confirmed before proceeding
to the next broker.

Runtime brokers were verified to have access to their own
certificate material but not another broker's private key
or the offline SCRAM bootstrap material.

All three obsolete bootstrap Kubernetes Secrets were
removed after successful transition.

Persistent volume identifiers remained unchanged.

## Remaining verification boundaries

- Full Spring Boot application integration in Kubernetes.
- Reusable end-to-end provisioning orchestration.
- Managed credential storage and automated rotation.
- AWS and Azure operational deployment verification.
- Cloud deployment script integration.

Local verification does not establish cloud availability
zone resilience or managed storage recovery guarantees.

No paid cloud infrastructure was provisioned for this test.