package com.euroflow.shipment.infrastructure.persistence;

import com.euroflow.shipment.domain.Shipment;
import com.euroflow.shipment.domain.ShipmentRepository;

import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

@Repository
@Transactional
public class PostgresShipmentRepository
        implements ShipmentRepository {

    private final SpringDataShipmentRepository repository;

    public PostgresShipmentRepository(
            SpringDataShipmentRepository repository) {

        this.repository = repository;
    }

    @Override
    public Shipment save(Shipment shipment) {

        if (shipment.getVersion() == null) {

            return repository.saveAndFlush(
                    ShipmentEntity.fromDomain(shipment)
            ).toDomain();
        }

        ShipmentEntity entity = repository
                .findByIdAndTenantId(
                        shipment.getId(),
                        shipment.getTenantId()
                )
                .orElseThrow(() ->
                        new ObjectOptimisticLockingFailureException(
                                ShipmentEntity.class,
                                shipment.getId()
                        )
                );

        if (!Objects.equals(
                entity.getVersion(),
                shipment.getVersion()
        )) {

            throw new ObjectOptimisticLockingFailureException(
                    ShipmentEntity.class,
                    shipment.getId()
            );
        }

        entity.updateStatus(shipment.getStatus());

        return repository.saveAndFlush(entity).toDomain();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Shipment> findByIdAndTenantId(
            UUID id,
            UUID tenantId) {

        return repository.findByIdAndTenantId(id, tenantId)
                .map(ShipmentEntity::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Shipment> findByTenantIdAndOrderId(
            UUID tenantId,
            UUID orderId) {

        return repository.findByTenantIdAndOrderId(
                tenantId,
                orderId
        ).map(ShipmentEntity::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Shipment> findByTenantIdAndTrackingNumber(
            UUID tenantId,
            String trackingNumber) {

        return repository.findByTenantIdAndTrackingNumber(
                tenantId,
                trackingNumber
        ).map(ShipmentEntity::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Shipment> findAllByTenantId(UUID tenantId) {

        return repository
                .findAllByTenantIdOrderByCreatedAtDesc(tenantId)
                .stream()
                .map(ShipmentEntity::toDomain)
                .toList();
    }
}
