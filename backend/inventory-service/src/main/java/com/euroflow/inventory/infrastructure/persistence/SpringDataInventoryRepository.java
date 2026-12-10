package com.euroflow.inventory.infrastructure.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SpringDataInventoryRepository
        extends JpaRepository<InventoryEntity, UUID> {

    Optional<InventoryEntity> findByIdAndTenantId(
            UUID id,
            UUID tenantId
    );

    Optional<InventoryEntity> findByTenantIdAndSku(
            UUID tenantId,
            String sku
    );

    List<InventoryEntity>
    findAllByTenantIdOrderByCreatedAtDesc(
            UUID tenantId
    );
}
