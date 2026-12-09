package com.euroflow.order.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateOrderRequest(

    @NotBlank(message = "Customer reference is required")
    @Size(max = 100, message = "Customer reference must not exceed 100 characters")
    String customerReference

) {
    
}