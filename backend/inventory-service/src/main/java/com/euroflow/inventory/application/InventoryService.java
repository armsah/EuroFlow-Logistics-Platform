package com.euroflow.inventory.application;

import com.euroflow.inventory.domain.InventoryItem;
import com.euroflow.inventory.domain.InventoryRepository;

import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Transactional
public class InventoryService {

    private final InventoryRepository repository;

    public InventoryService(
            InventoryRepository repository) {

        this.repository = repository;
    }

    public InventoryItem createItem(
            CreateInventoryItemCommand command) {

        InventoryItem item = new InventoryItem(
                command.tenantId(),
                command.sku(),
                command.initialQuantity()
        );

        if (repository.findByTenantIdAndSku(
                item.getTenantId(),
                item.getSku()
        ).isPresent()) {

            throw new DuplicateInventoryItemException(
                    item.getSku()
            );
        }

        return repository.save(item);
    }

    @Transactional(readOnly = true)
    public Optional<InventoryItem> getItem(
            UUID tenantId,
            UUID id) {

        return repository.findByIdAndTenantId(
                id,
                tenantId
        );
    }

    @Transactional(readOnly = true)
    public Optional<InventoryItem> getItemBySku(
            UUID tenantId,
            String sku) {

        return repository.findByTenantIdAndSku(
                tenantId,
                sku
        );
    }

    @Transactional(readOnly = true)
    public List<InventoryItem> getItems(UUID tenantId) {

        return repository.findAllByTenantId(tenantId);
    }

    public InventoryItem reserve(
            UUID tenantId,
            String sku,
            int quantity) {

        InventoryItem item = requireItem(tenantId, sku);

        item.reserve(quantity);

        return repository.save(item);
    }

    public InventoryItem release(
            UUID tenantId,
            String sku,
            int quantity) {

        InventoryItem item = requireItem(tenantId, sku);

        item.release(quantity);

        return repository.save(item);
    }

    public InventoryItem replenish(
            UUID tenantId,
            String sku,
            int quantity) {

        InventoryItem item = requireItem(tenantId, sku);

        item.replenish(quantity);

        return repository.save(item);
    }

    public InventoryItem consumeReserved(
            UUID tenantId,
            String sku,
            int quantity) {

        InventoryItem item = requireItem(tenantId, sku);

        item.consumeReserved(quantity);

        return repository.save(item);
    }

    private InventoryItem requireItem(
            UUID tenantId,
            String sku) {

        return repository.findByTenantIdAndSku(
                tenantId,
                sku
        ).orElseThrow(
                () -> new InventoryItemNotFoundException(sku)
        );
    }
}
