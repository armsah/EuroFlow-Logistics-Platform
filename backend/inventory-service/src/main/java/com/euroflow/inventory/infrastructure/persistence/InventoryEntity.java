package com.euroflow.inventory.infrastructure.persistence;

import com.euroflow.inventory.domain.InventoryItem;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "inventory_items")
public class InventoryEntity {

    @Id
    private UUID id;

    @Column(
            name = "tenant_id",
            nullable = false,
            updatable = false
    )
    private UUID tenantId;

    @Column(
            nullable = false,
            length = 100,
            updatable = false
    )
    private String sku;

    @Column(
            name = "total_quantity",
            nullable = false
    )
    private int totalQuantity;

    @Column(
            name = "reserved_quantity",
            nullable = false
    )
    private int reservedQuantity;

    @Column(
            name = "created_at",
            nullable = false,
            updatable = false
    )
    private Instant createdAt;

    @Version
    @Column(nullable = false)
    private Long version;

    protected InventoryEntity() {
    }

    public static InventoryEntity fromDomain(
            InventoryItem item) {

        InventoryEntity entity = new InventoryEntity();

        entity.id = item.getId();
        entity.tenantId = item.getTenantId();
        entity.sku = item.getSku();
        entity.totalQuantity = item.getTotalQuantity();
        entity.reservedQuantity = item.getReservedQuantity();
        entity.createdAt = item.getCreatedAt();
        entity.version = item.getVersion();

        return entity;
    }

    public InventoryItem toDomain() {

        return InventoryItem.rehydrate(
                id,
                tenantId,
                sku,
                totalQuantity,
                reservedQuantity,
                createdAt,
                version
        );
    }

    public void updateQuantities(InventoryItem item) {

        this.totalQuantity = item.getTotalQuantity();
        this.reservedQuantity = item.getReservedQuantity();
    }

    public Long getVersion() {
        return version;
    }
}
