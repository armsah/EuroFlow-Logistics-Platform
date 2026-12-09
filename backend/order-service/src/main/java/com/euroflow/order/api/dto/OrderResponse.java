package com.euroflow.order.api.dto;

import com.euroflow.order.domain.Order;
import com.euroflow.order.domain.OrderStatus;

import java.time.Instant;
import java.util.UUID;

public record OrderResponse(
    UUID id, 
    String customerReference,
    OrderStatus status,
    Instant createdAt
) {

    public static OrderResponse from(Order order) {
        return new OrderResponse(
            order.getId(),
            order.getCustomerReference(),
            order.getStatus(),
            order.getCreatedAt()
        );
    }
}