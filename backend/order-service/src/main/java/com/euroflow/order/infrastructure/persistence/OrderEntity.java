package com.euroflow.order.infrastructure.persistence;

import com.euroflow.order.domain.Order;
import com.euroflow.order.domain.OrderStatus;
import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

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

        return entity;
    }

    public Order toDomain() {
        return Order.rehydrate(
                id,
                tenantId,
                customerReference,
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