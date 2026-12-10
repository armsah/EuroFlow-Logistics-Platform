package com.euroflow.inventory.application;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.euroflow.events.EventContractRegistry;
import com.euroflow.events.EventEnvelope;
import com.euroflow.events.EventType;
import com.euroflow.events.InventoryRejectedPayload;
import com.euroflow.events.InventoryReservedPayload;
import com.euroflow.events.OrderCreatedPayload;
import com.euroflow.inventory.domain.InventoryRepository;
import com.euroflow.inventory.domain.InventoryReservation;
import com.euroflow.inventory.infrastructure.inbox.InventoryInbox;
import com.euroflow.inventory.infrastructure.persistence.ReservationRepository;

@Service
public class InventoryReservationService {

    private final InventoryRepository inventoryRepository;
    private final ReservationRepository reservationRepository;
    private final InventoryInbox inbox;
    private final InventoryEventOutbox outbox;

    public InventoryReservationService(
            InventoryRepository inventoryRepository,
            ReservationRepository reservationRepository,
            InventoryInbox inbox,
            InventoryEventOutbox outbox) {

        this.inventoryRepository = inventoryRepository;
        this.reservationRepository = reservationRepository;
        this.inbox = inbox;
        this.outbox = outbox;
    }

    @Transactional
    public void processOrderCreated(
            EventEnvelope<?> event) {

        EventContractRegistry.validate(event);

        if (event.eventType() != EventType.ORDER_CREATED) {
            throw new IllegalArgumentException(
                    "Unsupported event type");
        }

        if (!inbox.claim(event)) {
            return;
        }

        var payload = (OrderCreatedPayload) event.payload();

        if (!reservationRepository.claimOrder(
                event.tenantId(),
                payload.orderId(),
                event.eventId())) {

            return;
        }

        var item = inventoryRepository.findByTenantIdAndSku(
                event.tenantId(),
                payload.sku()
        );

        if (item.isEmpty()) {

            reject(event, payload, "SKU_NOT_FOUND");
            return;
        }

        var inventory = item.orElseThrow();

        if (inventory.getAvailableQuantity()
                < payload.quantity()) {

            reject(event, payload, "INSUFFICIENT_STOCK");
            return;
        }

        inventory.reserve(payload.quantity());

        var saved = inventoryRepository.save(inventory);

        var reservation = InventoryReservation.create(
                event.tenantId(),
                payload.orderId(),
                saved.getId(),
                payload.sku(),
                payload.quantity()
        );

        reservationRepository.save(reservation);

        outbox.append(EventEnvelope.create(
                EventType.INVENTORY_RESERVED,
                event.tenantId(),
                event.aggregateId(),
                event.correlationId(),
                event.eventId(),
                "inventory-service",

                new InventoryReservedPayload(
                        payload.orderId(),
                        saved.getId(),
                        reservation.id(),
                        payload.sku(),
                        payload.quantity()
                )
        ));
    }

    private void reject(
            EventEnvelope<?> event,
            OrderCreatedPayload payload,
            String reason) {

        outbox.append(EventEnvelope.create(
                EventType.INVENTORY_REJECTED,
                event.tenantId(),
                event.aggregateId(),
                event.correlationId(),
                event.eventId(),
                "inventory-service",

                new InventoryRejectedPayload(
                        payload.orderId(),
                        payload.sku(),
                        payload.quantity(),
                        reason
                )
        ));
    }
}
