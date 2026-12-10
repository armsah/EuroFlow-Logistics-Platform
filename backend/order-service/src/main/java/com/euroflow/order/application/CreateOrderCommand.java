package com.euroflow.order.application;

import java.util.UUID;

public record CreateOrderCommand(
        UUID tenantId,
        String customerReference,
        String sku,
        Integer quantity) {

    public CreateOrderCommand(
            UUID tenantId,
            String customerReference) {

        this(tenantId, customerReference, null, null);
    }

    public CreateOrderCommand {

        if ((sku == null) != (quantity == null)) {
            throw new IllegalArgumentException(
                    "SKU and quantity must be provided together");
        }
    }
}
