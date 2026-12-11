# EuroFlow System Architecture

## Application Architecture

~~~mermaid
flowchart TD
    User[Platform User] --> UI[Angular Dashboard]
    User --> IDP[Microsoft Entra ID]
    IDP --> UI
    UI --> Proxy[Nginx Reverse Proxy]
    Proxy --> Order[Order Service]
    Proxy --> Inventory[Inventory Service]
    Proxy --> Shipment[Shipment Service]
    Order --> ODB[(Orders Database)]
    Inventory --> IDB[(Inventory Database)]
    Shipment --> SDB[(Shipments Database)]
    Order <--> Kafka[Apache Kafka]
    Inventory <--> Kafka
    Shipment <--> Kafka
~~~

## Distributed Workflow

~~~mermaid
sequenceDiagram
    participant U as User
    participant O as Order Service
    participant K as Kafka
    participant I as Inventory Service
    participant S as Shipment Service

    U->>O: Create order
    O->>O: Persist order and outbox
    O->>K: OrderCreated
    K->>I: OrderCreated
    I->>I: Reserve inventory
    I->>K: InventoryReserved
    K->>S: InventoryReserved
    S->>S: Create shipment
    S->>K: ShipmentCreated
    K->>O: ShipmentCreated
    U->>S: Fulfillment actions
    S->>K: ShipmentStatusChanged
    K->>O: Update order status
~~~

## Observability

~~~mermaid
flowchart LR
    Apps[Spring Boot Services] --> Collector[OpenTelemetry Collector]
    Apps --> Prometheus
    Collector --> Tempo
    Collector --> Loki
    Prometheus --> Grafana
    Tempo --> Grafana
    Loki --> Grafana
~~~

## Multi-Cloud Architecture

~~~mermaid
flowchart TD
    Repo[Source Repository] --> CI[GitLab CI/CD]
    CI --> Images[Application Images]
    CI --> Charts[Helm Charts]
    TF[Terraform] --> Azure[Azure]
    TF --> AWS[AWS]
    Azure --> AKS[AKS - Live Verified]
    AWS --> EKS[EKS - Not Live Verified]
    Images --> AKS
    Images --> EKS
    Charts --> AKS
    Charts --> EKS
~~~

## Design Principles

- Independently deployable domain services.
- Database ownership per service.
- Event-driven integration.
- Transactional outbox and idempotent consumers.
- Saga-based coordination and compensation.
- Authenticated tenant isolation.
- Infrastructure as code.
- Automated testing and security gates.
- Portable application packaging.

## Architectural Boundaries

Logical diagrams do not establish production high availability.

Outbox processing provides reliable publication and retry mechanisms
but does not imply globally exactly-once processing.

Distributed tracing across asynchronous messaging does not establish
a single continuous trace across every business transaction.
