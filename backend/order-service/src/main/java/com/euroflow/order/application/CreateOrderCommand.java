package com.euroflow.order.application;

import java.util.UUID;
public record CreateOrderCommand(
    UUID tenantId,
    String customerReference
) {
    
}