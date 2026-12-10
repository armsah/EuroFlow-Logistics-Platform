package com.euroflow.inventory.application;

import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.euroflow.events.EventContractRegistry;
import com.euroflow.events.EventEnvelope;
import com.euroflow.events.EventType;
import com.euroflow.events.InventoryReleaseRequestedPayload;
import com.euroflow.events.InventoryReleasedPayload;
import com.euroflow.events.ShipmentStatusChangedPayload;
import com.euroflow.inventory.domain.InventoryRepository;
import com.euroflow.inventory.infrastructure.inbox.InventoryInbox;

@Service
public class InventoryCompensationService {

    private final InventoryRepository inventory;
    private final InventoryInbox inbox;
    private final InventoryEventOutbox outbox;
    private final JdbcTemplate jdbc;

    public InventoryCompensationService(
            InventoryRepository inventory,
            InventoryInbox inbox,
            InventoryEventOutbox outbox,
            JdbcTemplate jdbc) {

        this.inventory = inventory;
        this.inbox = inbox;
        this.outbox = outbox;
        this.jdbc = jdbc;
    }

    @Transactional
    public void process(EventEnvelope<?> event) {

        EventContractRegistry.validate(event);

        if (event.eventType()
                != EventType.INVENTORY_RELEASE_REQUESTED
                && event.eventType()
                != EventType.SHIPMENT_STATUS_CHANGED) {

            throw new IllegalArgumentException(
                    "Unsupported inventory lifecycle event");
        }

        if (!inbox.claim(event)) {
            return;
        }

        switch (event.eventType()) {

            case INVENTORY_RELEASE_REQUESTED ->
                    release(event);

            case SHIPMENT_STATUS_CHANGED ->
                    consumeIfDispatched(event);

            default -> throw new IllegalArgumentException(
                    "Unsupported event");
        }
    }

    private void release(EventEnvelope<?> event) {

        var payload =
                (InventoryReleaseRequestedPayload)
                        event.payload();

        var reservation = jdbc.queryForMap("""
                SELECT id, inventory_item_id,
                       sku, quantity, status
                FROM inventory_reservations
                WHERE tenant_id = ?
                  AND order_id = ?
                  AND id = ?
                FOR UPDATE
                """,
                event.tenantId(),
                payload.orderId(),
                payload.reservationId()
        );

        String status =
                (String) reservation.get("status");

        if ("RELEASED".equals(status)) {
            return;
        }

        if (!"RESERVED".equals(status)) {

            throw new IllegalStateException(
                    "Reservation cannot be released");
        }

        UUID itemId =
                (UUID) reservation.get("inventory_item_id");

        int quantity =
                ((Number) reservation.get("quantity"))
                        .intValue();

        String sku = (String) reservation.get("sku");

        var item = inventory.findByIdAndTenantId(
                itemId,
                event.tenantId()
        ).orElseThrow();

        item.release(quantity);

        inventory.save(item);

        jdbc.update("""
                UPDATE inventory_reservations
                SET status = 'RELEASED'
                WHERE id = ?
                  AND tenant_id = ?
                """,
                payload.reservationId(),
                event.tenantId()
        );

        outbox.append(EventEnvelope.create(
                EventType.INVENTORY_RELEASED,
                event.tenantId(),
                event.aggregateId(),
                event.correlationId(),
                event.eventId(),
                "inventory-service",

                new InventoryReleasedPayload(
                        payload.orderId(),
                        payload.reservationId(),
                        sku,
                        quantity
                )
        ));
    }

    private void consumeIfDispatched(
            EventEnvelope<?> event) {

        var payload =
                (ShipmentStatusChangedPayload)
                        event.payload();

        switch (payload.currentStatus()) {

            case IN_TRANSIT,
                 OUT_FOR_DELIVERY,
                 DELIVERED,
                 DELIVERY_FAILED -> {
            }

            default -> {
                return;
            }
        }

        var reservation = jdbc.queryForMap("""
                SELECT id, inventory_item_id,
                       quantity, status
                FROM inventory_reservations
                WHERE tenant_id = ?
                  AND order_id = ?
                FOR UPDATE
                """,
                event.tenantId(),
                payload.orderId()
        );

        String status =
                (String) reservation.get("status");

        if ("CONSUMED".equals(status)) {
            return;
        }

        if (!"RESERVED".equals(status)) {

            throw new IllegalStateException(
                    "Reservation cannot be consumed");
        }

        UUID itemId =
                (UUID) reservation.get("inventory_item_id");

        int quantity =
                ((Number) reservation.get("quantity"))
                        .intValue();

        var item = inventory.findByIdAndTenantId(
                itemId,
                event.tenantId()
        ).orElseThrow();

        item.consumeReserved(quantity);

        inventory.save(item);

        jdbc.update("""
                UPDATE inventory_reservations
                SET status = 'CONSUMED'
                WHERE id = ?
                  AND tenant_id = ?
                """,
                reservation.get("id"),
                event.tenantId()
        );
    }
}
