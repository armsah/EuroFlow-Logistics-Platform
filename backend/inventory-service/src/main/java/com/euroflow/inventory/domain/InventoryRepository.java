package com.euroflow.inventory.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface InventoryRepository {

    InventoryItem save(InventoryItem item);

    Optional<InventoryItem> findByIdAndTenantId(
            UUID id,
            UUID tenantId
    );

    Optional<InventoryItem> findByTenantIdAndSku(
            UUID tenantId,
            String sku
    );

    List<InventoryItem> findAllByTenantId(
            UUID tenantId
    );
}
