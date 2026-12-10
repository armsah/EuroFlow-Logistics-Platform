package com.euroflow.events;

import java.util.Objects;
import java.util.UUID;

public record InventoryReleasedPayload(
        UUID orderId,
        UUID reservationId,
        String sku,
        int quantity
) {

    public InventoryReleasedPayload {

        Objects.requireNonNull(orderId, "Order ID is required");
        Objects.requireNonNull(reservationId, "Reservation ID is required");

        EventValidation.requireText(sku, "SKU", 100);

        EventValidation.requirePositiveQuantity(quantity);
    }
}
