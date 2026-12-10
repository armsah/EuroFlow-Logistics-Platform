# Shipment Management and Operational Dashboard

## Overview

The EuroFlow Angular dashboard integrates authenticated Order,
Inventory and Shipment microservices into a unified logistics
operations workspace.

Shipment creation is driven by Kafka-based fulfilment following
successful inventory reservation.

## Implemented capabilities

- Tenant-scoped shipment retrieval.
- Tracking by tracking number or order UUID.
- Shipment search and lifecycle status filtering.
- Operational shipment metrics.
- Shipment lifecycle visualization.
- Status-dependent lifecycle actions.
- Delivery failure and retry handling.
- Cancellation with explicit confirmation.
- Collection synchronization after tracking and lifecycle actions.
- Permission-specific authentication recovery.
- Responsive shipment tables.
- Independent dashboard metrics for all three microservices.

## REST API integration

| Method | Endpoint | Purpose |
|---|---|---|
| GET | /api/v1/shipments | List shipments |
| GET | /api/v1/shipments/{id} | Retrieve shipment |
| GET | /api/v1/shipments/orders/{orderId} | Track by order |
| GET | /api/v1/shipments/tracking?trackingNumber={number} | Track by number |
| POST | /api/v1/shipments/{id}/actions | Execute lifecycle action |

Example action request: `{"action":"PREPARE"}`

## Shipment lifecycle

| Current state | Action | Next state |
|---|---|---|
| CREATED | PREPARE | READY_FOR_DISPATCH |
| CREATED | CANCEL | CANCELLED |
| READY_FOR_DISPATCH | DISPATCH | IN_TRANSIT |
| READY_FOR_DISPATCH | CANCEL | CANCELLED |
| IN_TRANSIT | OUT_FOR_DELIVERY | OUT_FOR_DELIVERY |
| OUT_FOR_DELIVERY | DELIVER | DELIVERED |
| OUT_FOR_DELIVERY | FAIL_DELIVERY | DELIVERY_FAILED |
| DELIVERY_FAILED | RETRY_DELIVERY | OUT_FOR_DELIVERY |

DELIVERED and CANCELLED are terminal states.

The frontend restricts displayed actions according to shipment
status. The backend remains the authoritative enforcement
boundary for lifecycle transitions and authorization.

## Distributed workflow

Angular communicates with the three microservices through
authenticated REST APIs.

The microservices communicate asynchronously through Apache Kafka
using transactional outbox and inbox processing, idempotent
event handling and saga coordination.

Inventory is reserved before shipment creation and consumed
following dispatch. Cancellation before dispatch triggers
inventory reservation release.

## Authentication and authorization

Microsoft Entra ID provides OAuth2 and OpenID Connect authentication.

Required delegated permissions:

- Shipments.Read.Delegated
- Shipments.Write.Delegated

The HTTP interceptor acquires the required scoped access token.

The backend validates JWT signatures, issuer, audience,
permissions and tenant identity.

Read and write authentication recovery are handled separately.
Failed shipment mutations are not automatically replayed.

MSAL client construction is isolated behind the Angular
MSAL_CLIENT injection token. Unit tests replace this dependency
with an explicit test provider rather than module-level mocking.

Runtime authentication configuration is excluded from Git.

## Error handling

| Condition | Frontend behavior |
|---|---|
| HTTP 401 | Offer authentication recovery |
| HTTP 403 | Display permission error |
| HTTP 404 | Display shipment-not-found error |
| HTTP 409 | Display state conflict and recommend refresh |
| Network failure | Display service availability error |
| Token acquisition failure | Offer authentication recovery |

Concurrent shipment operations are guarded by pending-operation
state.

## Operational dashboard

The dashboard retrieves independent metrics from the Order,
Inventory and Shipment APIs.

Each module maintains its own loading, error and authentication
recovery state.

An unavailable module is distinguished from a successfully
retrieved empty collection.

Dashboard counts represent loaded records rather than server-side
aggregated or paginated totals.

## Automated verification

| Test suite | Tests |
|---|---:|
| Shipment domain model | 17 |
| Shipment API service | 8 |
| Shipment status component | 9 |
| Shipment lifecycle component | 8 |
| Shipment management component | 31 |
| Operational dashboard component | 16 |
| Authentication service | 12 |
| Complete frontend regression suite | 337 |

The complete frontend suite passed three consecutive regression
runs across 24 test files.

## Local integration verification

| Scenario | Final order | Final shipment |
|---|---|---|
| Standard fulfilment | DELIVERED | DELIVERED |
| Delivery failure and retry | DELIVERED | DELIVERED |
| Cancellation before dispatch | CANCELLED | CANCELLED |

Inventory reconciliation:

| Operation | Total | Reserved | Available |
|---|---:|---:|---:|
| Initial inventory | 150 | 0 | 150 |
| Standard fulfilment of 5 units | 145 | 0 | 145 |
| Retry fulfilment of 3 units | 142 | 0 | 142 |
| Cancellation of 7 reserved units | 142 | 0 | 142 |

Cancellation released reserved stock without consuming it.

These scenarios were verified through the Angular interface
and PostgreSQL state inspection.

## Quality gates

| Command | Verified result |
|---|---|
| npm ci | Passed |
| npm run typecheck | Passed |
| npm run lint | Passed |
| npm run test:ci | 337/337 passed |
| npm run build:production | Passed |
| npm audit --audit-level=low | Zero vulnerabilities reported |
| npm audit --omit=dev --audit-level=low | Zero vulnerabilities reported |
| git diff --check | Passed |

## Production build baseline

| Metric | Size |
|---|---:|
| Initial bundle | 577.84 kB |
| Estimated initial transfer | 142.98 kB |
| Shipment lazy-loaded bundle | 17.90 kB |
| Dashboard lazy-loaded bundle | 8.64 kB |

## Known limitations

- Initial bundle exceeds the 500 kB warning threshold by 77.84 kB.
- Operational metrics are request-based rather than real-time.
- Server-side pagination and aggregated metrics are not implemented.
- Automated browser-based end-to-end testing remains future work.
- Local verification does not establish production scalability
  or cloud deployment readiness.


## Post-refactoring browser verification

- Microsoft Entra ID authentication: passed.
- Passkey authentication: passed.
- Authenticated dashboard API integration: passed.
- Shipment retrieval and lifecycle visualization: passed.
- Responsive shipment table scrolling: passed.
- Single-line action button rendering: passed.
- Sign-out redirection: passed.
- Reauthentication: passed.

Dashboard record counts:

- Orders: 3.
- Inventory items: 1.
- Shipments: 3.

Final shipment distribution:

- Delivered: 2.
- Cancelled: 1.
