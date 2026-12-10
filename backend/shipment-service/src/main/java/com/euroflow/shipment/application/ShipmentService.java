package com.euroflow.shipment.application;

import com.euroflow.shipment.domain.Shipment;
import com.euroflow.shipment.domain.ShipmentRepository;
import com.euroflow.shipment.domain.TrackingNumberGenerator;

import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Transactional
public class ShipmentService {

    private final ShipmentRepository repository;

    public ShipmentService(ShipmentRepository repository) {
        this.repository = repository;
    }

    public Shipment createShipment(CreateShipmentCommand command) {

        Shipment shipment = new Shipment(
                command.tenantId(),
                command.orderId(),
                TrackingNumberGenerator.generate()
        );

        if (repository.findByTenantIdAndOrderId(
                command.tenantId(),
                command.orderId()
        ).isPresent()) {

            throw new DuplicateShipmentException(
                    command.orderId()
            );
        }

        return repository.save(shipment);
    }

    @Transactional(readOnly = true)
    public Optional<Shipment> getShipment(
            UUID tenantId,
            UUID shipmentId) {

        return repository.findByIdAndTenantId(
                shipmentId,
                tenantId
        );
    }

    @Transactional(readOnly = true)
    public Optional<Shipment> getShipmentByOrder(
            UUID tenantId,
            UUID orderId) {

        return repository.findByTenantIdAndOrderId(
                tenantId,
                orderId
        );
    }

    @Transactional(readOnly = true)
    public Optional<Shipment> getShipmentByTrackingNumber(
            UUID tenantId,
            String trackingNumber) {

        return repository.findByTenantIdAndTrackingNumber(
                tenantId,
                trackingNumber
        );
    }

    @Transactional(readOnly = true)
    public List<Shipment> getShipments(UUID tenantId) {

        return repository.findAllByTenantId(tenantId);
    }

    public Shipment executeAction(
            UUID tenantId,
            UUID shipmentId,
            ShipmentAction action) {

        Shipment shipment = repository
                .findByIdAndTenantId(shipmentId, tenantId)
                .orElseThrow(() ->
                        new ShipmentNotFoundException(shipmentId)
                );

        switch (action) {

            case PREPARE -> shipment.prepareForDispatch();

            case DISPATCH -> shipment.dispatch();

            case OUT_FOR_DELIVERY -> shipment.markOutForDelivery();

            case DELIVER -> shipment.deliver();

            case FAIL_DELIVERY -> shipment.failDelivery();

            case RETRY_DELIVERY -> shipment.retryDelivery();

            case CANCEL -> shipment.cancel();
        }

        return repository.save(shipment);
    }
}
