package com.euroflow.order.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public class Order {

    public static final int MAX_CUSTOMER_REFERENCE_LENGTH = 100;
    public static final int MAX_SKU_LENGTH = 100;

    private final UUID id;
    private final UUID tenantId;
    private final String customerReference;
    private final String sku;
    private final Integer quantity;
    private final Instant createdAt;
    private final Long version;

    private OrderStatus status;

    public Order(UUID tenantId, String customerReference) {

        this(
                UUID.randomUUID(),
                tenantId,
                customerReference,
                null,
                null,
                OrderStatus.CREATED,
                Instant.now(),
                null
        );
    }

    public Order(
            UUID tenantId,
            String customerReference,
            String sku,
            int quantity) {

        this(
                UUID.randomUUID(),
                tenantId,
                customerReference,
                sku,
                quantity,
                OrderStatus.CREATED,
                Instant.now(),
                null
        );

        if (sku == null) {
            throw new IllegalArgumentException("SKU is required");
        }
    }

    private Order(
            UUID id,
            UUID tenantId,
            String customerReference,
            String sku,
            Integer quantity,
            OrderStatus status,
            Instant createdAt,
            Long version) {

        if (tenantId == null) {
            throw new IllegalArgumentException(
                    "Tenant ID is required");
        }

        if (customerReference == null
                || customerReference.isBlank()) {

            throw new IllegalArgumentException(
                    "Customer reference is required");
        }

        if (customerReference.length()
                > MAX_CUSTOMER_REFERENCE_LENGTH) {

            throw new IllegalArgumentException(
                    "Customer reference must not exceed "
                            + MAX_CUSTOMER_REFERENCE_LENGTH
                            + " characters");
        }

        if ((sku == null) != (quantity == null)) {
            throw new IllegalArgumentException(
                    "SKU and quantity must be provided together");
        }

        if (sku != null
                && (sku.isBlank()
                || sku.length() > MAX_SKU_LENGTH)) {

            throw new IllegalArgumentException("Invalid SKU");
        }

        if (quantity != null && quantity <= 0) {
            throw new IllegalArgumentException(
                    "Quantity must be greater than zero");
        }

        if (version != null && version < 0) {
            throw new IllegalArgumentException(
                    "Version cannot be negative");
        }

        this.id = Objects.requireNonNull(id);
        this.tenantId = tenantId;
        this.customerReference = customerReference;
        this.sku = sku;
        this.quantity = quantity;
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
            Long version) {

        return rehydrate(
                id,
                tenantId,
                customerReference,
                null,
                null,
                status,
                createdAt,
                version
        );
    }

    public static Order rehydrate(
            UUID id,
            UUID tenantId,
            String customerReference,
            String sku,
            Integer quantity,
            OrderStatus status,
            Instant createdAt,
            Long version) {

        return new Order(
                id,
                tenantId,
                customerReference,
                sku,
                quantity,
                status,
                createdAt,
                Objects.requireNonNull(version)
        );
    }

    public void reserveInventory() {
        transitionTo(
                OrderStatus.CREATED,
                OrderStatus.INVENTORY_RESERVED);
    }

    public void rejectInventory() {
        transitionTo(
                OrderStatus.CREATED,
                OrderStatus.INVENTORY_REJECTED);
    }

    public void createShipment() {
        transitionTo(
                OrderStatus.INVENTORY_RESERVED,
                OrderStatus.SHIPMENT_CREATED);
    }

    public void ship() {
        transitionTo(
                OrderStatus.SHIPMENT_CREATED,
                OrderStatus.SHIPPED);
    }

    public void deliver() {
        transitionTo(
                OrderStatus.SHIPPED,
                OrderStatus.DELIVERED);
    }

    public void cancel() {

        if (status != OrderStatus.CREATED
            && status != OrderStatus.INVENTORY_RESERVED
            && status != OrderStatus.SHIPMENT_CREATED) {

            throw new IllegalStateException(
                "Order cannot be cancelled in status " + status
            );
        }

        status = OrderStatus.CANCELLED;
    }

    private void transitionTo(
            OrderStatus expected,
            OrderStatus next) {

        if (status != expected) {
            throw new IllegalStateException(
                    "Cannot transition from "
                            + status + " to " + next);
        }

        this.status = next;
    }

    public boolean hasProductDetails() {
        return sku != null && quantity != null;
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

    public String getSku() {
        return sku;
    }

    public Integer getQuantity() {
        return quantity;
    }

    public OrderStatus getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Long getVersion() {
        return version;
    }
}
