package com.euroflow.order.api.dto;

import java.time.Instant;
import java.util.UUID;

import com.euroflow.order.domain.Order;
import com.euroflow.order.domain.OrderStatus;

public record OrderResponse(
        UUID id,
        String customerReference,
        String sku,
        Integer quantity,
        OrderStatus status,
        Instant createdAt) {

    public OrderResponse(
            UUID id,
            String customerReference,
            OrderStatus status,
            Instant createdAt) {

        this(
                id,
                customerReference,
                null,
                null,
                status,
                createdAt
        );
    }

    public static OrderResponse from(Order order) {

        return new OrderResponse(
                order.getId(),
                order.getCustomerReference(),
                order.getSku(),
                order.getQuantity(),
                order.getStatus(),
                order.getCreatedAt()
        );
    }
}
