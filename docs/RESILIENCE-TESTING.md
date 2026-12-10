# EuroFlow Resilience and Fault Recovery Testing

## Objective

Validate service recovery, dependency recovery, transactional
outbox reliability and eventual cross-service consistency
during controlled infrastructure interruptions.

## Architecture mechanisms

- Transactional outbox
- Kafka producer idempotence
- Consumer inbox deduplication
- Retry and dead-letter handling
- Saga-based workflow coordination
- Deferred event reconciliation
- PostgreSQL transactional persistence
- Optimistic locking
- Docker health checks
- Connection pool recovery
- Eventual consistency

## Automated resilience scenarios

### Microservice interruption

Each backend microservice is stopped independently.

The validator confirms API unavailability, restarts the
service, waits for container health and verifies authenticated
API availability.

### PostgreSQL outage

PostgreSQL is temporarily stopped.

The validator observes failure of a database-dependent
request, restarts PostgreSQL and verifies that all three
authenticated APIs become operational.

### Kafka outage

The validator creates a uniquely identified inventory item
containing 100 units and temporarily stops Kafka.

An order requesting five units is submitted while the broker
is unavailable.

The validator confirms:

- Order creation succeeds.
- The order remains retrievable.
- The corresponding shipment does not yet exist.

After restarting Kafka, the validator confirms:

- Automatic shipment creation.
- Correct shipment-to-order association.
- Reservation of five inventory units.
- Total inventory remains 100 units.
- Available inventory becomes 95 units.

This demonstrates externally observable recovery consistent
with the transactional outbox architecture.

### Recovered order fulfillment

The recovered shipment progresses through preparation,
dispatch, out-for-delivery and delivery.

The validator waits for eventual order synchronization and
verifies the final inventory state.

Expected final state:

| Resource | Expected state |
|---|---|
| Order | DELIVERED |
| Shipment | DELIVERED |
| Total inventory | 95 |
| Reserved inventory | 0 |
| Available inventory | 95 |

## Execution

Run from the repository root:

    ./scripts/validate-resilience.ps1

Override the recovery timeout:

    ./scripts/validate-resilience.ps1 -RecoveryTimeoutSeconds 300

A valid Microsoft Entra API access token is required.

The token is stored temporarily in the process environment
and is not written to the resilience report.

## Safety controls

- Local Docker Compose environment only.
- Explicit service stop and start operations.
- No database volume deletion.
- No container image rebuilding.
- Automatic restoration attempts in finally blocks.
- Bounded recovery polling.
- Unique test data.
- Generated reports excluded from Git.

Do not execute against production or shared environments.

## Reports

Raw execution results:

    resilience-reports/resilience-summary.json

Measured results:

    docs/RESILIENCE-RESULTS.md

## CI strategy

Existing GitLab backend integration tests remain responsible
for automated application-level failure handling validation.

Infrastructure interruption tests are executed locally on
demand against a dedicated Docker Compose environment.

They are intentionally excluded from shared CI runners until
an isolated disposable environment is provisioned.

## Limitations

The scenarios use controlled service stops rather than abrupt
process termination or network partition injection.

The Kafka test validates externally observable recovery but
does not directly inspect outbox database records.

The suite does not independently establish exactly-once
processing, exhaustive duplicate delivery protection,
dead-letter replay or zero data loss.

Multi-node failover, availability-zone failures, backup
restoration and disaster recovery require separate testing.

Test records remain in the development database.

Measured durations are not production RTO or RPO guarantees.
