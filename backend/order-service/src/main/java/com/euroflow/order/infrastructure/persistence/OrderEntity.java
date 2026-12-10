package com.euroflow.order.infrastructure.persistence;

import java.time.Instant;
import java.util.UUID;

import com.euroflow.order.domain.Order;
import com.euroflow.order.domain.OrderStatus;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

@Entity
@Table(name = "orders")
public class OrderEntity {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(
            name = "customer_reference",
            nullable = false,
            updatable = false,
            length = Order.MAX_CUSTOMER_REFERENCE_LENGTH
    )
    private String customerReference;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private OrderStatus status;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Version
    @Column(nullable = false)
    private Long version;

    @Column(name = "sku", length = 100, updatable = false)
    private String sku;

    @Column(name = "quantity", updatable = false)
    private Integer quantity;

    protected OrderEntity() {
    }

    public static OrderEntity fromDomain(Order order) {
        OrderEntity entity = new OrderEntity();

        entity.id = order.getId();
        entity.tenantId = order.getTenantId();
        entity.customerReference = order.getCustomerReference();
        entity.status = order.getStatus();
        entity.createdAt = order.getCreatedAt();
        entity.version = order.getVersion();
        entity.sku = order.getSku();
        entity.quantity = order.getQuantity();

        return entity;
    }

    public Order toDomain() {
        return Order.rehydrate(
                id,
                tenantId,
                customerReference,
                sku,
                quantity,
                status,
                createdAt,
                version
        );
    }

    public Long getVersion() {
        return version;
    }

    public void updateStatus(OrderStatus status) {
        this.status = status;
    }
}
