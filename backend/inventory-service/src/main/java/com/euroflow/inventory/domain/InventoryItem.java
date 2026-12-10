package com.euroflow.inventory.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public class InventoryItem {

    public static final int MAX_SKU_LENGTH = 100;

    private final UUID id;
    private final UUID tenantId;
    private final String sku;
    private final Instant createdAt;
    private final Long version;

    private int totalQuantity;
    private int reservedQuantity;

    public InventoryItem(
            UUID tenantId,
            String sku,
            int initialQuantity) {

        this(
                UUID.randomUUID(),
                tenantId,
                sku,
                initialQuantity,
                0,
                Instant.now(),
                null
        );
    }

    private InventoryItem(
            UUID id,
            UUID tenantId,
            String sku,
            int totalQuantity,
            int reservedQuantity,
            Instant createdAt,
            Long version) {

        if (tenantId == null) {
            throw new IllegalArgumentException(
                    "Tenant ID is required"
            );
        }

        if (sku == null || sku.isBlank()) {
            throw new IllegalArgumentException(
                    "SKU is required"
            );
        }

        if (sku.length() > MAX_SKU_LENGTH) {
            throw new IllegalArgumentException(
                    "SKU must not exceed "
                            + MAX_SKU_LENGTH + " characters"
            );
        }

        if (totalQuantity < 0) {
            throw new IllegalArgumentException(
                    "Total quantity cannot be negative"
            );
        }

        if (reservedQuantity < 0
                || reservedQuantity > totalQuantity) {

            throw new IllegalArgumentException(
                    "Invalid reserved quantity"
            );
        }

        if (version != null && version < 0) {
            throw new IllegalArgumentException(
                    "Version cannot be negative"
            );
        }

        this.id = Objects.requireNonNull(id);
        this.tenantId = tenantId;
        this.sku = sku;
        this.totalQuantity = totalQuantity;
        this.reservedQuantity = reservedQuantity;
        this.createdAt = Objects.requireNonNull(createdAt);
        this.version = version;
    }

    public static InventoryItem rehydrate(
            UUID id,
            UUID tenantId,
            String sku,
            int totalQuantity,
            int reservedQuantity,
            Instant createdAt,
            Long version) {

        return new InventoryItem(
                id,
                tenantId,
                sku,
                totalQuantity,
                reservedQuantity,
                createdAt,
                Objects.requireNonNull(version)
        );
    }

    public void reserve(int quantity) {

        validatePositiveQuantity(quantity);

        if (quantity > getAvailableQuantity()) {

            throw new InsufficientStockException(
                    sku,
                    quantity,
                    getAvailableQuantity()
            );
        }

        reservedQuantity += quantity;
    }

    public void release(int quantity) {

        validatePositiveQuantity(quantity);

        if (quantity > reservedQuantity) {

            throw new IllegalStateException(
                    "Cannot release more than reserved quantity"
            );
        }

        reservedQuantity -= quantity;
    }

    public void replenish(int quantity) {

        validatePositiveQuantity(quantity);

        if (quantity > Integer.MAX_VALUE - totalQuantity) {

            throw new IllegalArgumentException(
                    "Inventory quantity exceeds maximum capacity"
            );
        }

        totalQuantity += quantity;
    }

    public void consumeReserved(int quantity) {

        validatePositiveQuantity(quantity);

        if (quantity > reservedQuantity) {

            throw new IllegalStateException(
                    "Cannot consume more than reserved quantity"
            );
        }

        reservedQuantity -= quantity;
        totalQuantity -= quantity;
    }

    private void validatePositiveQuantity(int quantity) {

        if (quantity <= 0) {

            throw new IllegalArgumentException(
                    "Quantity must be greater than zero"
            );
        }
    }

    public UUID getId() {
        return id;
    }

    public UUID getTenantId() {
        return tenantId;
    }

    public String getSku() {
        return sku;
    }

    public int getTotalQuantity() {
        return totalQuantity;
    }

    public int getReservedQuantity() {
        return reservedQuantity;
    }

    public int getAvailableQuantity() {
        return totalQuantity - reservedQuantity;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Long getVersion() {
        return version;
    }
}
