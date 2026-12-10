package com.euroflow.inventory.api.dto;

import com.euroflow.inventory.domain.InventoryItem;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record ReplenishInventoryRequest(

        @NotBlank(message = "SKU is required")
        @Size(max = InventoryItem.MAX_SKU_LENGTH)
        String sku,

        @NotNull(message = "Quantity is required")
        @Positive(message = "Quantity must be greater than zero")
        Integer quantity

) {
}
