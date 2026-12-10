package com.euroflow.events;

import java.util.Objects;
import java.util.UUID;

public record OrderCreatedPayload(
        UUID orderId,
        String customerReference,
        String sku,
        int quantity
) {

    public OrderCreatedPayload {

        Objects.requireNonNull(orderId, "Order ID is required");

        EventValidation.requireText(
                customerReference, "Customer reference", 100);

        EventValidation.requireText(sku, "SKU", 100);

        EventValidation.requirePositiveQuantity(quantity);
    }
}
