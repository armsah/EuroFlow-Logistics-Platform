package com.euroflow.inventory.api.dto;

import com.euroflow.inventory.domain.InventoryItem;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CreateInventoryItemRequest(

        @NotBlank(message = "SKU is required")
        @Size(
                max = InventoryItem.MAX_SKU_LENGTH,
                message = "SKU must not exceed {max} characters"
        )
        String sku,

        @NotNull(message = "Initial quantity is required")
        @Min(
                value = 0,
                message = "Initial quantity cannot be negative"
        )
        Integer initialQuantity

) {
}
