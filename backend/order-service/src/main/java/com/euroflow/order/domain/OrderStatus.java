package com.euroflow.order.domain;

public enum OrderStatus {
    
    CREATED,
    INVENTORY_RESERVED,
    INVENTORY_REJECTED,
    SHIPMENT_CREATED,
    SHIPPED,
    DELIVERED,
    CANCELLED
}
