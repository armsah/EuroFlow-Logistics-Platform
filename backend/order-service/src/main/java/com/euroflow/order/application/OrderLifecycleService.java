package com.euroflow.order.application;

import java.util.UUID;

import org.springframework.context.annotation.Profile;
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

        if (event.eventType()
                != EventType.SHIPMENT_STATUS_CHANGED
                && event.eventType()
                != EventType.SHIPMENT_CREATION_FAILED
                && event.eventType()
                != EventType.INVENTORY_RELEASED) {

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
        ).orElseThrow();

        var saga = jdbc.queryForMap("""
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

        switch (event.eventType()) {

            case SHIPMENT_STATUS_CHANGED -> {

                var payload =
                        (ShipmentStatusChangedPayload)
                                event.payload();

                if (!payload.shipmentId().equals(
                        saga.get("shipment_id"))) {

                    throw new IllegalStateException(
                            "Shipment does not match saga");
                }

                long currentVersion =
                        ((Number) saga.get("shipment_version"))
                                .longValue();

                if (payload.shipmentVersion()
                        < currentVersion) {

                    return;
                }

                if (payload.shipmentVersion()
                        == currentVersion) {

                    if (!payload.currentStatus().name().equals(
                            saga.get("shipment_status"))) {

                        throw new IllegalStateException(
                                "Conflicting shipment version");
                    }

                    return;
                }

                if (!"RESERVED".equals(
                        saga.get("inventory_state"))
                        || !"CREATED".equals(
                        saga.get("shipment_state"))) {

                    throw new IllegalStateException(
                            "Saga prerequisites incomplete");
                }

                if (!"NONE".equals(
                        saga.get("compensation_state"))) {

                    throw new IllegalStateException(
                            "Shipment lifecycle conflicts with compensation");
                }

                if (order.getStatus() == OrderStatus.DELIVERED
                        || order.getStatus() == OrderStatus.CANCELLED) {

                    throw new IllegalStateException(
                            "Order has reached a terminal state");
                }

                switch (payload.currentStatus()) {

                    case IN_TRANSIT,
                         OUT_FOR_DELIVERY,
                         DELIVERY_FAILED -> {

                        if (order.getStatus()
                                == OrderStatus.SHIPMENT_CREATED) {

                            order.ship();

                            repository.save(order);

                        } else if (order.getStatus()
                                != OrderStatus.SHIPPED) {

                            throw new IllegalStateException(
                                    "Order cannot be shipped");
                        }
                    }

                    case DELIVERED -> {

                        if (order.getStatus()
                                == OrderStatus.SHIPMENT_CREATED) {

                            order.ship();
                        }

                        if (order.getStatus()
                                != OrderStatus.SHIPPED) {

                            throw new IllegalStateException(
                                    "Order cannot be delivered");
                        }

                        order.deliver();

                        repository.save(order);
                    }

                    case CANCELLED -> {

                        if (order.getStatus()
                                != OrderStatus.SHIPMENT_CREATED) {

                            throw new IllegalStateException(
                                    "Dispatched order cannot be cancelled");
                        }

                        requestRelease(
                                event,
                                (UUID) saga.get("reservation_id"),
                                "SHIPMENT_CANCELLED"
                        );
                    }

                    case READY_FOR_DISPATCH -> {

                        if (order.getStatus()
                                != OrderStatus.SHIPMENT_CREATED) {

                            throw new IllegalStateException(
                                    "Invalid shipment preparation state");
                        }
                    }

                    default -> throw new IllegalStateException(
                            "Invalid shipment lifecycle status");
                }

                jdbc.update("""
                        UPDATE order_sagas
                        SET shipment_version = ?,
                            shipment_status = ?,
                            updated_at = NOW()
                        WHERE tenant_id = ?
                          AND order_id = ?
                        """,
                        payload.shipmentVersion(),
                        payload.currentStatus().name(),
                        tenantId,
                        orderId
                );
            }

            case SHIPMENT_CREATION_FAILED -> {

                var payload =
                        (ShipmentCreationFailedPayload)
                                event.payload();

                if (!payload.reservationId().equals(
                        saga.get("reservation_id"))
                        || !"PENDING".equals(
                        saga.get("shipment_state"))
                        || !"RESERVED".equals(
                        saga.get("inventory_state"))) {

                    throw new IllegalStateException(
                            "Invalid shipment failure outcome");
                }

                requestRelease(
                        event,
                        payload.reservationId(),
                        payload.reason()
                );
            }

            case INVENTORY_RELEASED -> {

                var payload =
                        (InventoryReleasedPayload)
                                event.payload();

                if (!payload.reservationId().equals(
                        saga.get("reservation_id"))
                        || !payload.sku().equals(order.getSku())
                        || payload.quantity()
                                != order.getQuantity()) {

                    throw new IllegalStateException(
                            "Released reservation does not match order");
                }

                if ("COMPLETED".equals(
                        saga.get("compensation_state"))) {

                    return;
                }

                if (!"REQUESTED".equals(
                        saga.get("compensation_state"))) {

                    throw new IllegalStateException(
                            "Compensation was not requested");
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
                        tenantId,
                        orderId
                );
            }

            default -> throw new IllegalArgumentException(
                    "Unsupported lifecycle event");
        }
    }

    private void requestRelease(
            EventEnvelope<?> event,
            UUID reservationId,
            String reason) {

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

        outbox.append(EventEnvelope.create(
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
        ));
    }
}