package com.euroflow.order.application;

import java.util.Map;
import java.util.UUID;

import org.springframework.context.annotation.Profile;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.euroflow.events.EventContractRegistry;
import com.euroflow.events.EventEnvelope;
import com.euroflow.events.EventType;
import com.euroflow.events.InventoryReleaseRequestedPayload;
import com.euroflow.events.InventoryReleasedPayload;
import com.euroflow.events.ShipmentCreationFailedPayload;
import com.euroflow.events.ShipmentStatusChangedPayload;
import com.euroflow.order.domain.Order;
import com.euroflow.order.domain.OrderRepository;
import com.euroflow.order.domain.OrderStatus;
import com.euroflow.order.infrastructure.inbox.OrderInbox;

@Service
@Profile("postgres")
public class OrderLifecycleService {

    private final OrderRepository repository;

    private final OrderInbox inbox;

    private final OrderEventOutbox outbox;

    private final JdbcTemplate jdbc;

    public OrderLifecycleService(
            OrderRepository repository,
            OrderInbox inbox,
            OrderEventOutbox outbox,
            JdbcTemplate jdbc) {

        this.repository = repository;
        this.inbox = inbox;
        this.outbox = outbox;
        this.jdbc = jdbc;
    }

    @Transactional
    public void process(EventEnvelope<?> event) {

        EventContractRegistry.validate(event);

        if (event.eventType() != EventType.SHIPMENT_STATUS_CHANGED
                && event.eventType() != EventType.SHIPMENT_CREATION_FAILED
                && event.eventType() != EventType.INVENTORY_RELEASED) {

            throw new IllegalArgumentException(
                    "Unsupported order lifecycle event");
        }

        if (!inbox.claim(event)) {
            return;
        }

        UUID tenantId = event.tenantId();

        UUID orderId = event.aggregateId();

        jdbc.queryForObject("""
                SELECT id
                FROM orders
                WHERE tenant_id = ?
                  AND id = ?
                FOR UPDATE
                """,
                UUID.class,
                tenantId,
                orderId
        );

        Order order = repository.findByIdAndTenantId(
                orderId,
                tenantId
        ).orElseThrow(() -> new IllegalStateException(
                "Order not found for tenant"));

        Map<String, Object> saga;

        try {

            saga = jdbc.queryForMap("""
                    SELECT reservation_id,
                           shipment_id,
                           shipment_version,
                           shipment_status,
                           inventory_state,
                           shipment_state,
                           compensation_state
                    FROM order_sagas
                    WHERE tenant_id = ?
                      AND order_id = ?
                    FOR UPDATE
                    """,
                    tenantId,
                    orderId
            );

        } catch (EmptyResultDataAccessException exception) {

            throw new SagaPrerequisiteException(
                    "Order saga has not been initialized");
        }

        switch (event.eventType()) {

            case SHIPMENT_STATUS_CHANGED ->
                    processShipmentStatusChanged(
                            event,
                            order,
                            saga
                    );

            case SHIPMENT_CREATION_FAILED ->
                    processShipmentCreationFailed(
                            event,
                            saga
                    );

            case INVENTORY_RELEASED ->
                    processInventoryReleased(
                            event,
                            order,
                            saga
                    );

            default -> throw new IllegalArgumentException(
                    "Unsupported lifecycle event");
        }
    }

    private void processShipmentStatusChanged(
            EventEnvelope<?> event,
            Order order,
            Map<String, Object> saga) {

        var payload =
                (ShipmentStatusChangedPayload) event.payload();

        if ("REJECTED".equals(saga.get("inventory_state"))) {

            throw new IllegalStateException(
                    "Shipment cannot exist for rejected inventory");
        }

        if ("PENDING".equals(saga.get("shipment_state"))
                || "PENDING".equals(saga.get("inventory_state"))) {

            throw new SagaPrerequisiteException(
                    "Shipment saga prerequisites incomplete");
        }

        if (!payload.shipmentId().equals(
                saga.get("shipment_id"))) {

            throw new IllegalStateException(
                    "Shipment does not match saga");
        }

        long currentVersion =
                ((Number) saga.get("shipment_version"))
                        .longValue();

        long incomingVersion =
                payload.shipmentVersion();

        String incomingStatus =
                payload.currentStatus().name();

        if (incomingVersion < currentVersion) {
            return;
        }

        if (incomingVersion == currentVersion) {

            if (!incomingStatus.equals(
                    saga.get("shipment_status"))) {

                throw new IllegalStateException(
                        "Conflicting shipment status version");
            }

            return;
        }

        if (!"RESERVED".equals(
                saga.get("inventory_state"))
                || !"CREATED".equals(
                        saga.get("shipment_state"))) {

            throw new IllegalStateException(
                    "Shipment lifecycle prerequisites invalid");
        }

        if (!"NONE".equals(
                saga.get("compensation_state"))) {

            throw new IllegalStateException(
                    "Order compensation already initiated");
        }

        if (order.getStatus() == OrderStatus.DELIVERED
                || order.getStatus() == OrderStatus.CANCELLED) {

            throw new IllegalStateException(
                    "Order has reached a terminal state");
        }

        switch (payload.currentStatus()) {

            case READY_FOR_DISPATCH -> {

                requireOrderStatus(
                        order,
                        OrderStatus.SHIPMENT_CREATED
                );
            }

            case IN_TRANSIT,
                 OUT_FOR_DELIVERY,
                 DELIVERY_FAILED -> {

                if (order.getStatus()
                        == OrderStatus.SHIPMENT_CREATED) {

                    order.ship();

                    repository.save(order);

                } else {

                    requireOrderStatus(
                            order,
                            OrderStatus.SHIPPED
                    );
                }
            }

            case DELIVERED -> {

                if (order.getStatus()
                        == OrderStatus.SHIPMENT_CREATED) {

                    order.ship();
                }

                requireOrderStatus(
                        order,
                        OrderStatus.SHIPPED
                );

                order.deliver();

                repository.save(order);
            }

            case CANCELLED -> {

                requireOrderStatus(
                        order,
                        OrderStatus.SHIPMENT_CREATED
                );

                requestRelease(
                        event,
                        (UUID) saga.get("reservation_id"),
                        "SHIPMENT_CANCELLED"
                );
            }

            default -> throw new IllegalArgumentException(
                    "Unsupported shipment lifecycle status");
        }

        jdbc.update("""
                UPDATE order_sagas
                SET shipment_version = ?,
                    shipment_status = ?,
                    updated_at = NOW()
                WHERE tenant_id = ?
                  AND order_id = ?
                """,
                incomingVersion,
                incomingStatus,
                event.tenantId(),
                event.aggregateId()
        );
    }

    private void processShipmentCreationFailed(
            EventEnvelope<?> event,
            Map<String, Object> saga) {

        var payload =
                (ShipmentCreationFailedPayload) event.payload();

        if ("PENDING".equals(
                saga.get("inventory_state"))) {

            throw new SagaPrerequisiteException(
                    "Inventory reservation outcome not received");
        }

        if (!payload.reservationId().equals(
                saga.get("reservation_id"))) {

            throw new IllegalStateException(
                    "Reservation does not match saga");
        }

        if (!"RESERVED".equals(
                saga.get("inventory_state"))) {

            throw new IllegalStateException(
                    "Inventory has not been reserved");
        }

        if (!"PENDING".equals(
                saga.get("shipment_state"))) {

            throw new IllegalStateException(
                    "Shipment creation outcome conflicts with saga");
        }

        requestRelease(
                event,
                payload.reservationId(),
                payload.reason()
        );
    }

    private void processInventoryReleased(
            EventEnvelope<?> event,
            Order order,
            Map<String, Object> saga) {

        var payload =
                (InventoryReleasedPayload) event.payload();

        if (!payload.reservationId().equals(
                saga.get("reservation_id"))) {

            throw new IllegalStateException(
                    "Released reservation does not match saga");
        }

        if (!order.hasProductDetails()
                || !payload.sku().equals(order.getSku())
                || payload.quantity() != order.getQuantity()) {

            throw new IllegalStateException(
                    "Released inventory does not match order");
        }

        String compensationState =
                (String) saga.get("compensation_state");

        if ("COMPLETED".equals(compensationState)) {
            return;
        }

        if (!"REQUESTED".equals(compensationState)) {

            throw new IllegalStateException(
                    "Inventory release was not requested");
        }

        order.cancel();

        repository.save(order);

        jdbc.update("""
                UPDATE order_sagas
                SET compensation_state = 'COMPLETED',
                    updated_at = NOW()
                WHERE tenant_id = ?
                  AND order_id = ?
                """,
                event.tenantId(),
                event.aggregateId()
        );
    }

    private void requestRelease(
            EventEnvelope<?> event,
            UUID reservationId,
            String reason) {

        if (reservationId == null) {

            throw new IllegalStateException(
                    "Reservation identifier is required");
        }

        int updated = jdbc.update("""
                UPDATE order_sagas
                SET compensation_state = 'REQUESTED',
                    updated_at = NOW()
                WHERE tenant_id = ?
                  AND order_id = ?
                  AND compensation_state = 'NONE'
                """,
                event.tenantId(),
                event.aggregateId()
        );

        if (updated == 0) {
            return;
        }

        var releaseEvent = EventEnvelope.create(
                EventType.INVENTORY_RELEASE_REQUESTED,
                event.tenantId(),
                event.aggregateId(),
                event.correlationId(),
                event.eventId(),
                "order-service",

                new InventoryReleaseRequestedPayload(
                        event.aggregateId(),
                        reservationId,
                        reason
                )
        );

        outbox.append(releaseEvent);
    }

    private void requireOrderStatus(
            Order order,
            OrderStatus expectedStatus) {

        if (order.getStatus() != expectedStatus) {

            throw new IllegalStateException(
                    "Expected order status "
                            + expectedStatus
                            + " but found "
                            + order.getStatus()
            );
        }
    }
}
