package com.euroflow.order.api.dto;

import com.euroflow.order.domain.Order;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateOrderRequest(

        @NotBlank(message = "Customer reference is required")
        @Size(
                max = Order.MAX_CUSTOMER_REFERENCE_LENGTH,
                message = "Customer reference must not exceed {max} characters"
        )
        String customerReference

) {
}