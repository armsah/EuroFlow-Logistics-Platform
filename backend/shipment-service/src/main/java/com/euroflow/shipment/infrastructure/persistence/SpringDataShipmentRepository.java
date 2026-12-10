package com.euroflow.shipment.infrastructure.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SpringDataShipmentRepository
        extends JpaRepository<ShipmentEntity, UUID> {

    Optional<ShipmentEntity> findByIdAndTenantId(
            UUID id,
            UUID tenantId
    );

    Optional<ShipmentEntity> findByTenantIdAndOrderId(
            UUID tenantId,
            UUID orderId
    );

    Optional<ShipmentEntity> findByTenantIdAndTrackingNumber(
            UUID tenantId,
            String trackingNumber
    );

    List<ShipmentEntity> findAllByTenantIdOrderByCreatedAtDesc(
            UUID tenantId
    );
}
