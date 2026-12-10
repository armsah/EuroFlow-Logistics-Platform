package com.euroflow.shipment.infrastructure.persistence;

import com.euroflow.shipment.domain.Shipment;
import com.euroflow.shipment.domain.ShipmentStatus;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.Id;
import jakarta.persistence.Column;
import jakarta.persistence.Version;
import jakarta.persistence.Enumerated;
import jakarta.persistence.EnumType;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "shipments")
public class ShipmentEntity {

    @Id
    private UUID id;

    @Column(
            name = "tenant_id",
            nullable = false,
            updatable = false
    )
    private UUID tenantId;

    @Column(
            name = "order_id",
            nullable = false,
            updatable = false
    )
    private UUID orderId;

    @Column(
            name = "tracking_number",
            nullable = false,
            updatable = false,
            length = 100
    )
    private String trackingNumber;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private ShipmentStatus status;

    @Column(
            name = "created_at",
            nullable = false,
            updatable = false
    )
    private Instant createdAt;

    @Version
    @Column(nullable = false)
    private Long version;

    protected ShipmentEntity() {
    }

    public static ShipmentEntity fromDomain(Shipment shipment) {

        ShipmentEntity entity = new ShipmentEntity();

        entity.id = shipment.getId();
        entity.tenantId = shipment.getTenantId();
        entity.orderId = shipment.getOrderId();
        entity.trackingNumber = shipment.getTrackingNumber();
        entity.status = shipment.getStatus();
        entity.createdAt = shipment.getCreatedAt();
        entity.version = shipment.getVersion();

        return entity;
    }

    public Shipment toDomain() {

        return Shipment.rehydrate(
                id,
                tenantId,
                orderId,
                trackingNumber,
                status,
                createdAt,
                version
        );
    }

    public void updateStatus(ShipmentStatus status) {
        this.status = status;
    }

    public Long getVersion() {
        return version;
    }
}
