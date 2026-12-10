package com.euroflow.order.api.dto;

import com.euroflow.order.domain.Order;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record CreateOrderRequest(

        @NotBlank(message = "Customer reference is required")
        @Size(
                max = Order.MAX_CUSTOMER_REFERENCE_LENGTH,
                message = "Customer reference must not exceed {max} characters"
        )
        String customerReference,

        @Size(max = Order.MAX_SKU_LENGTH)
        String sku,

        @Positive
        Integer quantity

) {

    public CreateOrderRequest(String customerReference) {
        this(customerReference, null, null);
    }

    @AssertTrue(message = "Valid SKU and quantity must be provided together")
    public boolean isProductDetailsValid() {

        if (sku == null && quantity == null) {
            return true;
        }

        return sku != null
                && !sku.isBlank()
                && quantity != null
                && quantity > 0;
    }
}
