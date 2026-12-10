# EuroFlow Inventory Management

## Capabilities

- Typed inventory REST API integration
- Inventory item creation
- Stock replenishment
- Reactive form validation
- Total, reserved and available stock metrics
- Reservation utilization visualization
- Stock availability classification
- Client-side SKU search and stock filtering
- Loading, success and error states
- Duplicate in-flight mutation prevention
- Interactive authentication recovery
- Responsive inventory management interface

## REST endpoints

GET /api/v1/inventory

GET /api/v1/inventory/{id}

POST /api/v1/inventory

POST /api/v1/inventory/replenishments

## Authentication

Read operations require Inventory.Read.Delegated.

Write operations require Inventory.Write.Delegated.

Tenant identity is derived from the validated JWT.

The frontend does not send a client-controlled tenant ID.

Microsoft Entra API registration must issue version 2
access tokens through api.requestedAccessTokenVersion.

## Stock classification

Available: more than 10 available units.

Low stock: between 1 and 10 available units.

Out of stock: zero available units.

The low-stock threshold is a frontend presentation policy,
not a backend inventory reservation rule.

## Distributed workflow

Inventory reservation, release and consumption remain
internal backend operations coordinated through Kafka.

The frontend cannot directly modify reserved quantities.

## Reliability

Inventory mutations are not automatically retried.

After an ambiguous network failure, refresh inventory
before attempting another mutation.

Client-side duplicate submission prevention does not
replace server-side HTTP request idempotency.

Authentication recovery does not replay failed mutations.

Inventory changes are retrieved through manual refresh.

Server-side pagination and configurable stock thresholds
are future enhancements.
