package com.euroflow.inventory.application;

import java.util.UUID;

public record CreateInventoryItemCommand(
        UUID tenantId,
        String sku,
        int initialQuantity
) {
}
