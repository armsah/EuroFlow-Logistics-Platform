package com.euroflow.inventory.api.dto;

import com.euroflow.inventory.domain.InventoryItem;

import java.time.Instant;
import java.util.UUID;

public record InventoryItemResponse(

        UUID id,
        String sku,
        int totalQuantity,
        int reservedQuantity,
        int availableQuantity,
        Instant createdAt,
        Long version

) {

    public static InventoryItemResponse from(
            InventoryItem item) {

        return new InventoryItemResponse(
                item.getId(),
                item.getSku(),
                item.getTotalQuantity(),
                item.getReservedQuantity(),
                item.getAvailableQuantity(),
                item.getCreatedAt(),
                item.getVersion()
        );
    }
}
