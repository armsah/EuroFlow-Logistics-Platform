package com.euroflow.order.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public class Order {

    public static final int MAX_CUSTOMER_REFERENCE_LENGTH = 100;

    private final UUID id;
    private final UUID tenantId;
    private final String customerReference;
    private final Instant createdAt;
    private final Long version;

    private OrderStatus status;

    public Order(UUID tenantId, String customerReference) {
        this(
                UUID.randomUUID(),
                tenantId,
                customerReference,
                OrderStatus.CREATED,
                Instant.now(),
                null
        );
    }

    private Order(
            UUID id,
            UUID tenantId,
            String customerReference,
            OrderStatus status,
            Instant createdAt,
            Long version
    ) {
        if (tenantId == null) {
            throw new IllegalArgumentException("Tenant ID is required");
        }

        if (customerReference == null || customerReference.isBlank()) {
            throw new IllegalArgumentException("Customer reference is required");
        }

        if (customerReference.length() > MAX_CUSTOMER_REFERENCE_LENGTH) {
            throw new IllegalArgumentException(
                    "Customer reference must not exceed "
                            + MAX_CUSTOMER_REFERENCE_LENGTH
                            + " characters"
            );
        }

        if (version != null && version < 0) {
            throw new IllegalArgumentException("Version cannot be negative");
        }

        this.id = Objects.requireNonNull(id);
        this.tenantId = tenantId;
        this.customerReference = customerReference;
        this.status = Objects.requireNonNull(status);
        this.createdAt = Objects.requireNonNull(createdAt);
        this.version = version;
    }

    public static Order rehydrate(
            UUID id,
            UUID tenantId,
            String customerReference,
            OrderStatus status,
            Instant createdAt,
            Long version
    ) {
        return new Order(
                id,
                tenantId,
                customerReference,
                status,
                createdAt,
                Objects.requireNonNull(version)
        );
    }

    public void reserveInventory() {
        transitionTo(OrderStatus.CREATED, OrderStatus.INVENTORY_RESERVED);
    }

    public void rejectInventory() {
        transitionTo(OrderStatus.CREATED, OrderStatus.INVENTORY_REJECTED);
    }

    public void createShipment() {
        transitionTo(
                OrderStatus.INVENTORY_RESERVED,
                OrderStatus.SHIPMENT_CREATED
        );
    }

    public void ship() {
        transitionTo(OrderStatus.SHIPMENT_CREATED, OrderStatus.SHIPPED);
    }

    public void deliver() {
        transitionTo(OrderStatus.SHIPPED, OrderStatus.DELIVERED);
    }

    public void cancel() {
        transitionTo(OrderStatus.CREATED, OrderStatus.CANCELLED);
    }

    private void transitionTo(OrderStatus expected, OrderStatus next) {
        if (status != expected) {
            throw new IllegalStateException(
                    "Cannot transition from " + status + " to " + next
            );
        }

        this.status = next;
    }

    public UUID getId() {
        return id;
    }

    public UUID getTenantId() {
        return tenantId;
    }

    public String getCustomerReference() {
        return customerReference;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public OrderStatus getStatus() {
        return status;
    }

    public Long getVersion() {
        return version;
    }
}