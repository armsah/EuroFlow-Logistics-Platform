package com.euroflow.inventory.domain;

import java.util.Objects;
import java.util.UUID;

public record InventoryReservation(
        UUID id,
        UUID tenantId,
        UUID orderId,
        UUID inventoryItemId,
        String sku,
        int quantity) {

    public InventoryReservation {

        Objects.requireNonNull(id);
        Objects.requireNonNull(tenantId);
        Objects.requireNonNull(orderId);
        Objects.requireNonNull(inventoryItemId);

        if (sku == null || sku.isBlank()
                || sku.length() > 100) {
            throw new IllegalArgumentException("Invalid SKU");
        }

        if (quantity <= 0) {
            throw new IllegalArgumentException(
                    "Quantity must be positive");
        }
    }

    public static InventoryReservation create(
            UUID tenantId,
            UUID orderId,
            UUID inventoryItemId,
            String sku,
            int quantity) {

        return new InventoryReservation(
                UUID.randomUUID(),
                tenantId,
                orderId,
                inventoryItemId,
                sku,
                quantity
        );
    }
}
