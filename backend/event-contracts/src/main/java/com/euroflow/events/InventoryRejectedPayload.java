package com.euroflow.events;

import java.util.Objects;
import java.util.UUID;

public record InventoryRejectedPayload(
        UUID orderId,
        String sku,
        int requestedQuantity,
        String reason
) {

    public InventoryRejectedPayload {

        Objects.requireNonNull(orderId, "Order ID is required");

        EventValidation.requireText(sku, "SKU", 100);

        EventValidation.requirePositiveQuantity(requestedQuantity);

        EventValidation.requireText(reason, "Reason", 500);
    }
}
