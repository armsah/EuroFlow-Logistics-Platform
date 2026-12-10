package com.euroflow.events;

import java.util.Objects;
import java.util.UUID;

public record InventoryReservedPayload(
        UUID orderId,
        UUID inventoryItemId,
        UUID reservationId,
        String sku,
        int quantity
) {

    public InventoryReservedPayload {

        Objects.requireNonNull(orderId, "Order ID is required");
        Objects.requireNonNull(inventoryItemId, "Inventory item ID is required");
        Objects.requireNonNull(reservationId, "Reservation ID is required");

        EventValidation.requireText(sku, "SKU", 100);

        EventValidation.requirePositiveQuantity(quantity);
    }
}
