# EuroFlow Resilience Validation Results

Recorded: 2026-12-11 00:04:53 +02:00

## Environment

- Deployment: local Docker Compose
- Authentication: Microsoft Entra ID
- Database: PostgreSQL
- Messaging: Apache Kafka
- Baseline source revision: 19ffea6

## Measured recovery results

| Scenario | Duration (seconds) | Result |
|---|---:|---|
| order-service interruption and recovery | 26.58 | PASS |
| inventory-service interruption and recovery | 26.22 | PASS |
| shipment-service interruption and recovery | 26.22 | PASS |
| PostgreSQL outage and recovery | 10.77 | PASS |
| Kafka outage and transactional outbox recovery | 7.62 | PASS |
| Recovered order fulfillment | 3.38 | PASS |

## Verified evidence

- order-service interruption and recovery: Outage HTTP 504; recovered HTTP 200; all APIs operational.
- inventory-service interruption and recovery: Outage HTTP 504; recovered HTTP 200; all APIs operational.
- shipment-service interruption and recovery: Outage HTTP 504; recovered HTTP 200; all APIs operational.
- PostgreSQL outage and recovery: Database-dependent API failed during outage; all APIs recovered.
- Kafka outage and transactional outbox recovery: Order persisted during outage; shipment created and inventory reserved after recovery.
- Recovered order fulfillment: Order DELIVERED; shipment DELIVERED; inventory 95 total, 0 reserved, 95 available.

## Final consistency

- Order status: DELIVERED
- Shipment status: DELIVERED
- Total inventory: 95
- Reserved inventory: 0
- Available inventory: 95
- All six resilience scenarios passed.

## Measurement limitations

Recovery durations are local observations, not production RTO guarantees.
The fulfillment duration measures workflow completion rather than recovery.
Container image equivalence to the source revision is not independently verified.
Controlled service stops do not simulate abrupt host or infrastructure loss.
The test does not establish zero data loss across arbitrary workloads.
