# EuroFlow — Cloud-Native Logistics Platform

## Overview

EuroFlow is a distributed logistics application designed to coordinate order management, inventory reservation and shipment fulfillment.

I developed this project to explore the engineering challenges involved in building reliable business applications where multiple independent services must work together, maintain data consistency and recover from operational failures.

The project covers the complete development lifecycle, from domain modelling and application development to automated testing, cloud deployment and operational monitoring.

## 1. What problem is solved?

Logistics operations involve several interconnected processes. Placing an order requires checking stock availability, reserving inventory, creating a shipment and tracking its progress until delivery.

These processes become more complicated when inventory is insufficient, orders are cancelled, deliveries fail or individual services become temporarily unavailable.

EuroFlow automates this workflow while maintaining consistency across service boundaries. It also provides a centralized dashboard through which users can manage orders, monitor inventory and control shipment operations.

## 2. What is the architecture?

The application is divided into three independently deployable services, each responsible for a specific business domain and its own database.

~~~mermaid
flowchart TD
    User[User] --> Dashboard[Web Dashboard]
    Dashboard --> Order[Order Service]
    Dashboard --> Inventory[Inventory Service]
    Dashboard --> Shipment[Shipment Service]
    Order --> OrdersDB[(Orders)]
    Inventory --> InventoryDB[(Inventory)]
    Shipment --> ShipmentsDB[(Shipments)]
    Order <--> Kafka[Event Broker]
    Inventory <--> Kafka
    Shipment <--> Kafka
~~~

The backend is implemented in Java with Spring Boot, while the web application uses Angular. Services communicate asynchronously through Kafka and maintain their data in PostgreSQL.

The infrastructure is separated from the application, allowing the same services to run locally or within a cloud environment.

See the [Architecture Overview](../docs/ARCHITECTURE-OVERVIEW.md) for further details.

## 3. What senior engineering problems are solved?

The main engineering challenge was coordinating distributed business transactions without introducing unnecessary dependencies between services.

The implementation addresses several practical problems:

- Maintaining consistency across independent databases through saga-based coordination and compensating transactions.
- Preventing inconsistencies between database transactions and event publication through the transactional outbox pattern.
- Handling duplicate messages, concurrent updates, delayed events and temporary service failures.
- Enforcing authentication, authorization and tenant-level data isolation.
- Investigating distributed application behaviour through traces, metrics and structured logs.
- Establishing repeatable deployment procedures and automated quality and security checks.

The recorded backend verification includes 596 passing tests and 87.88% aggregate line coverage. Six controlled resilience scenarios also passed.

The application was successfully deployed to Azure, where both public and authenticated end-to-end workflows were verified.

## 4. How can I run or inspect the demo?

The complete application can be started locally without provisioning cloud infrastructure.

The following documents provide the necessary instructions and verification results:

- [Local setup and execution](../docs/DOCKER-COMPOSE.md)
- [Azure deployment verification](../docs/AZURE-DEPLOYMENT-VERIFICATION.md)
- [End-to-end testing](../docs/END-TO-END-TESTING.md)
- [Performance testing results](../docs/PERFORMANCE-RESULTS.md)
- [Resilience testing results](../docs/RESILIENCE-RESULTS.md)

The temporary Azure environment was removed after successful verification to avoid ongoing infrastructure costs.

## 5. Current limitations and next milestones

EuroFlow has reached its initial release candidate, `v1.0.0-rc.1`.

Although the core business workflows have been implemented and verified, several areas require further work before production adoption:

- Live AWS deployment and verification.
- Complete remote CI/CD pipeline verification.
- Completion of dependency vulnerability scanning following the NVD authentication issue.
- Highly available messaging infrastructure.
- Disaster recovery, backup restoration and extended reliability testing.

These limitations are documented in the [Production Readiness Assessment](../docs/PRODUCTION-READINESS.md) and [Release Verification](../docs/RELEASE-VERIFICATION.md).

EuroFlow is a software engineering portfolio project with verified application workflows, rather than a production-certified logistics product.