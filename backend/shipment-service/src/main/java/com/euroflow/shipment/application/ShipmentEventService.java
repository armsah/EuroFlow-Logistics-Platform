package com.euroflow.shipment.application;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.euroflow.events.EventContractRegistry;
import com.euroflow.events.EventEnvelope;
import com.euroflow.events.EventType;
import com.euroflow.events.InventoryReservedPayload;
import com.euroflow.events.ShipmentCreatedPayload;
import com.euroflow.shipment.domain.ShipmentRepository;
import com.euroflow.shipment.infrastructure.inbox.ShipmentInbox;

@Service
public class ShipmentEventService {

    private final ShipmentService shipmentService;
    private final ShipmentRepository repository;
    private final ShipmentInbox inbox;
    private final ShipmentEventOutbox outbox;

    public ShipmentEventService(
            ShipmentService shipmentService,
            ShipmentRepository repository,
            ShipmentInbox inbox,
            ShipmentEventOutbox outbox) {

        this.shipmentService = shipmentService;
        this.repository = repository;
        this.inbox = inbox;
        this.outbox = outbox;
    }

    @Transactional
    public void processInventoryReserved(
            EventEnvelope<?> event) {

        EventContractRegistry.validate(event);

        if (event.eventType() != EventType.INVENTORY_RESERVED) {
            throw new IllegalArgumentException(
                    "Unsupported event type");
        }

        if (!inbox.claim(event)) {
            return;
        }

        var payload =
                (InventoryReservedPayload) event.payload();

        if (repository.findByTenantIdAndOrderId(
                event.tenantId(),
                payload.orderId()).isPresent()) {

            return;
        }

        var shipment = shipmentService.createShipment(
                new CreateShipmentCommand(
                        event.tenantId(),
                        payload.orderId()
                )
        );

        outbox.append(EventEnvelope.create(
                EventType.SHIPMENT_CREATED,
                event.tenantId(),
                event.aggregateId(),
                event.correlationId(),
                event.eventId(),
                "shipment-service",

                new ShipmentCreatedPayload(
                        payload.orderId(),
                        shipment.getId(),
                        shipment.getTrackingNumber()
                )
        ));
    }
}
