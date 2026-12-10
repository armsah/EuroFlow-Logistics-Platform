package com.euroflow.order.application;

import java.util.UUID;

import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.euroflow.events.EventContractRegistry;
import com.euroflow.events.EventEnvelope;
import com.euroflow.events.EventType;
import com.euroflow.events.InventoryRejectedPayload;
import com.euroflow.events.InventoryReservedPayload;
import com.euroflow.events.ShipmentCreatedPayload;
import com.euroflow.order.domain.Order;
import com.euroflow.order.domain.OrderRepository;
import com.euroflow.order.domain.OrderStatus;
import com.euroflow.order.infrastructure.inbox.OrderInbox;

@Service
@Profile("postgres")
public class OrderSagaService {

    private final OrderRepository repository;
    private final OrderInbox inbox;
    private final JdbcTemplate jdbc;

    public OrderSagaService(
            OrderRepository repository,
            OrderInbox inbox,
            JdbcTemplate jdbc) {

        this.repository = repository;
        this.inbox = inbox;
        this.jdbc = jdbc;
    }

    @Transactional
    public void process(EventEnvelope<?> event) {

        EventContractRegistry.validate(event);

        if (event.eventType() != EventType.INVENTORY_RESERVED
                && event.eventType() != EventType.INVENTORY_REJECTED
                && event.eventType() != EventType.SHIPMENT_CREATED) {

            throw new IllegalArgumentException(
                    "Unsupported saga event");
        }

        if (!inbox.claim(event)) {
            return;
        }

        UUID tenantId = event.tenantId();
        UUID orderId = event.aggregateId();

        // Serialize saga updates for the same order.
        var lockedOrders = jdbc.queryForList("""
                SELECT id
                FROM orders
                WHERE id = ? AND tenant_id = ?
                FOR UPDATE
                """,
                UUID.class,
                orderId,
                tenantId
        );

        if (lockedOrders.isEmpty()) {
            throw new IllegalStateException(
                    "Order not found for saga event");
        }

        Order order = repository.findByIdAndTenantId(
                orderId, tenantId
        ).orElseThrow();

        jdbc.update("""
                INSERT INTO order_sagas (
                    tenant_id, order_id
                )
                VALUES (?, ?)
                ON CONFLICT (tenant_id, order_id)
                DO NOTHING
                """,
                tenantId,
                orderId
        );

        switch (event.eventType()) {

            case INVENTORY_RESERVED -> {

                var payload =
                        (InventoryReservedPayload) event.payload();

                validateProduct(
                        order,
                        payload.sku(),
                        payload.quantity());

                int updated = jdbc.update("""
                        UPDATE order_sagas
                        SET inventory_state = 'RESERVED',
                            reservation_id = ?,
                            updated_at = NOW()
                        WHERE tenant_id = ?
                          AND order_id = ?
                          AND (
                              inventory_state = 'PENDING'
                              OR (
                                  inventory_state = 'RESERVED'
                                  AND reservation_id = ?
                              )
                          )
                        """,
                        payload.reservationId(),
                        tenantId,
                        orderId,
                        payload.reservationId()
                );

                requireUpdate(updated);
            }

            case INVENTORY_REJECTED -> {

                var payload =
                        (InventoryRejectedPayload) event.payload();

                validateProduct(
                        order,
                        payload.sku(),
                        payload.requestedQuantity());

                int updated = jdbc.update("""
                        UPDATE order_sagas
                        SET inventory_state = 'REJECTED',
                            updated_at = NOW()
                        WHERE tenant_id = ?
                          AND order_id = ?
                          AND inventory_state IN (
                              'PENDING', 'REJECTED'
                          )
                          AND shipment_state = 'PENDING'
                        """,
                        tenantId,
                        orderId
                );

                requireUpdate(updated);
            }

            case SHIPMENT_CREATED -> {

                var payload =
                        (ShipmentCreatedPayload) event.payload();

                int updated = jdbc.update("""
                        UPDATE order_sagas
                        SET shipment_state = 'CREATED',
                            shipment_id = ?,
                            updated_at = NOW()
                        WHERE tenant_id = ?
                          AND order_id = ?
                          AND inventory_state <> 'REJECTED'
                          AND (
                              shipment_state = 'PENDING'
                              OR shipment_id = ?
                          )
                        """,
                        payload.shipmentId(),
                        tenantId,
                        orderId,
                        payload.shipmentId()
                );

                requireUpdate(updated);
            }

            default -> throw new IllegalArgumentException(
                    "Unsupported saga event");
        }

        reconcile(order);
    }

    private void reconcile(Order order) {

        var state = jdbc.queryForMap("""
                SELECT inventory_state, shipment_state
                FROM order_sagas
                WHERE tenant_id = ? AND order_id = ?
                """,
                order.getTenantId(),
                order.getId()
        );

        String inventoryState =
                (String) state.get("inventory_state");

        String shipmentState =
                (String) state.get("shipment_state");

        boolean changed = false;

        if (order.getStatus() == OrderStatus.CREATED) {

            if ("REJECTED".equals(inventoryState)) {

                order.rejectInventory();
                changed = true;

            } else if ("RESERVED".equals(inventoryState)) {

                order.reserveInventory();
                changed = true;
            }
        }

        if (order.getStatus() == OrderStatus.INVENTORY_RESERVED
                && "CREATED".equals(shipmentState)) {

            order.createShipment();
            changed = true;
        }

        if (changed) {
            repository.save(order);
        }
    }

    private void validateProduct(
            Order order,
            String sku,
            int quantity) {

        if (!order.hasProductDetails()
                || !sku.equals(order.getSku())
                || quantity != order.getQuantity()) {

            throw new IllegalStateException(
                    "Event product details do not match order");
        }
    }

    private void requireUpdate(int updated) {

        if (updated != 1) {

            throw new IllegalStateException(
                    "Conflicting saga event");
        }
    }
}
