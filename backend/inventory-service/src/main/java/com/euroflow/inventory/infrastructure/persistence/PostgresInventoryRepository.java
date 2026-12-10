package com.euroflow.inventory.infrastructure.persistence;

import com.euroflow.inventory.domain.InventoryItem;
import com.euroflow.inventory.domain.InventoryRepository;

import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

@Repository
@Transactional
public class PostgresInventoryRepository
        implements InventoryRepository {

    private final SpringDataInventoryRepository repository;

    public PostgresInventoryRepository(
            SpringDataInventoryRepository repository) {

        this.repository = repository;
    }

    @Override
    public InventoryItem save(InventoryItem item) {

        if (item.getVersion() == null) {

            return repository.saveAndFlush(
                    InventoryEntity.fromDomain(item)
            ).toDomain();
        }

        InventoryEntity entity = repository
                .findByIdAndTenantId(
                        item.getId(),
                        item.getTenantId()
                )
                .orElseThrow(
                        () -> new ObjectOptimisticLockingFailureException(
                                InventoryEntity.class,
                                item.getId()
                        )
                );

        if (!Objects.equals(
                entity.getVersion(),
                item.getVersion()
        )) {

            throw new ObjectOptimisticLockingFailureException(
                    InventoryEntity.class,
                    item.getId()
            );
        }

        entity.updateQuantities(item);

        return repository.saveAndFlush(entity)
                .toDomain();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<InventoryItem> findByIdAndTenantId(
            UUID id,
            UUID tenantId) {

        return repository.findByIdAndTenantId(
                id,
                tenantId
        ).map(InventoryEntity::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<InventoryItem> findByTenantIdAndSku(
            UUID tenantId,
            String sku) {

        return repository.findByTenantIdAndSku(
                tenantId,
                sku
        ).map(InventoryEntity::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public List<InventoryItem> findAllByTenantId(
            UUID tenantId) {

        return repository
                .findAllByTenantIdOrderByCreatedAtDesc(tenantId)
                .stream()
                .map(InventoryEntity::toDomain)
                .toList();
    }
}
