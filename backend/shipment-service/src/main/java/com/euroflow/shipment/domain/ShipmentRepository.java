package com.euroflow.shipment.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ShipmentRepository {

    Shipment save(Shipment shipment);

    Optional<Shipment> findByIdAndTenantId(
            UUID id,
            UUID tenantId
    );

    Optional<Shipment> findByTenantIdAndOrderId(
            UUID tenantId,
            UUID orderId
    );

    Optional<Shipment> findByTenantIdAndTrackingNumber(
            UUID tenantId,
            String trackingNumber
    );

    List<Shipment> findAllByTenantId(
            UUID tenantId
    );
}
