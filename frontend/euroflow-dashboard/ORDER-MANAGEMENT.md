# EuroFlow Order Management

## Capabilities

- Typed REST API client
- Reactive order creation form
- Customer reference and SKU validation
- Positive integer quantity validation
- Tenant-scoped order retrieval
- Order status visualization
- Client-side search and status filtering
- Loading, success and error states
- Duplicate in-flight submission prevention
- Interactive authentication recovery
- Responsive operational order table

## REST endpoints

GET /api/v1/orders

GET /api/v1/orders/{id}

POST /api/v1/orders

## Authentication

Read operations request Orders.Read.Delegated.

Write operations request Orders.Write.Delegated.

The backend derives tenant identity from the validated JWT.

The frontend does not supply X-Tenant-Id.

## Local development

Start the PostgreSQL infrastructure and authenticated
order-service with the postgres profile.

Configure Microsoft Entra ID authentication and start
the Angular development server at http://localhost:4200.

## Reliability

Order creation requests are not automatically retried.

After an ambiguous network failure, refresh existing
orders before attempting another creation request.

Preventing duplicate in-flight submissions does not
provide server-side HTTP request idempotency.

Authentication recovery does not automatically replay
order creation requests.

Order status changes are retrieved through manual refresh.

Server-side pagination and automatic status refresh
are future scalability enhancements.
