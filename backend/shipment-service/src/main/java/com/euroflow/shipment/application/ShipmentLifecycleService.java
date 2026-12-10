package com.euroflow.shipment.application;

import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.euroflow.events.EventEnvelope;
import com.euroflow.events.EventType;
import com.euroflow.events.ShipmentEventStatus;
import com.euroflow.events.ShipmentStatusChangedPayload;
import com.euroflow.shipment.domain.Shipment;

@Service
public class ShipmentLifecycleService {

    private final ShipmentService shipments;
    private final ShipmentEventOutbox outbox;

    public ShipmentLifecycleService(
            ShipmentService shipments,
            ShipmentEventOutbox outbox) {

        this.shipments = shipments;
        this.outbox = outbox;
    }

    @Transactional
    public Shipment executeAction(
            UUID tenantId,
            UUID shipmentId,
            ShipmentAction action) {

        Shipment previous = shipments.getShipment(
                tenantId, shipmentId
        ).orElseThrow(
                () -> new ShipmentNotFoundException(shipmentId)
        );

        ShipmentEventStatus previousStatus =
                ShipmentEventStatus.valueOf(
                        previous.getStatus().name()
                );

        Shipment updated = shipments.executeAction(
                tenantId,
                shipmentId,
                action
        );

        outbox.append(EventEnvelope.create(
                EventType.SHIPMENT_STATUS_CHANGED,
                tenantId,
                updated.getOrderId(),
                updated.getOrderId(),
                null,
                "shipment-service",

                new ShipmentStatusChangedPayload(
                        updated.getOrderId(),
                        updated.getId(),
                        previousStatus,
                        ShipmentEventStatus.valueOf(
                                updated.getStatus().name()
                        ),
                        updated.getVersion()
                )
        ));

        return updated;
    }
}
