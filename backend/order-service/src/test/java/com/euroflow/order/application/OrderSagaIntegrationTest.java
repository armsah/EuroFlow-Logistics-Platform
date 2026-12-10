package com.euroflow.order.application;

import com.euroflow.events.*;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import com.euroflow.events.EventEnvelope;
import com.euroflow.events.EventType;
import com.euroflow.events.InventoryRejectedPayload;
import com.euroflow.events.InventoryReservedPayload;
import com.euroflow.events.ShipmentCreatedPayload;
import com.euroflow.order.domain.OrderStatus;

@Testcontainers
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.NONE,
        properties = {
                "euroflow.messaging.enabled=false",
                "euroflow.outbox.scheduling-enabled=false"
        }
)
@ActiveProfiles({"postgres", "test"})
class OrderSagaIntegrationTest {

    @Container
    static final PostgreSQLContainer POSTGRES =
            new PostgreSQLContainer("postgres:17-alpine")
                    .withDatabaseName("saga_test")
                    .withUsername("test")
                    .withPassword("test");

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {

        registry.add("spring.datasource.url",
                POSTGRES::getJdbcUrl);

        registry.add("spring.datasource.username",
                POSTGRES::getUsername);

        registry.add("spring.datasource.password",
                POSTGRES::getPassword);
    }

    @Autowired
    private OrderService orders;

    @Autowired
    private OrderSagaService saga;

    @Autowired
    private JdbcTemplate jdbc;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    private UUID tenantId;
    private UUID orderId;
    private UUID reservationId;
    private UUID shipmentId;

    @BeforeEach
    void setUp() {

        jdbc.update("DELETE FROM order_sagas");
        jdbc.update("DELETE FROM inbox_events");
        jdbc.update("DELETE FROM outbox_events");
        jdbc.update("DELETE FROM orders");

        tenantId = UUID.randomUUID();
        reservationId = UUID.randomUUID();
        shipmentId = UUID.randomUUID();

        orderId = orders.createOrder(
                new CreateOrderCommand(
                        tenantId, "REF", "SKU", 10)
        ).getId();
    }

    private EventEnvelope<?> reserved() {

        return EventEnvelope.create(
                EventType.INVENTORY_RESERVED,
                tenantId,
                orderId,
                orderId,
                UUID.randomUUID(),
                "inventory-service",

                new InventoryReservedPayload(
                        orderId,
                        UUID.randomUUID(),
                        reservationId,
                        "SKU",
                        10
                )
        );
    }

    private EventEnvelope<?> rejected() {

        return EventEnvelope.create(
                EventType.INVENTORY_REJECTED,
                tenantId,
                orderId,
                orderId,
                UUID.randomUUID(),
                "inventory-service",

                new InventoryRejectedPayload(
                        orderId,
                        "SKU",
                        10,
                        "INSUFFICIENT_STOCK"
                )
        );
    }

    private EventEnvelope<?> shipmentCreated() {

        return EventEnvelope.create(
                EventType.SHIPMENT_CREATED,
                tenantId,
                orderId,
                orderId,
                UUID.randomUUID(),
                "shipment-service",

                new ShipmentCreatedPayload(
                        orderId,
                        shipmentId,
                        "EF-TRACKING"
                )
        );
    }

    private OrderStatus status() {

        return orders.getOrder(
                orderId, tenantId
        ).orElseThrow().getStatus();
    }

    private long inboxCount() {

        return jdbc.queryForObject(
                "SELECT COUNT(*) FROM inbox_events",
                Long.class
        );
    }

    @Test
    void shouldMarkInventoryReserved() {

        saga.process(reserved());

        assertEquals(
                OrderStatus.INVENTORY_RESERVED,
                status());
    }

    @Test
    void shouldMarkInventoryRejected() {

        saga.process(rejected());

        assertEquals(
                OrderStatus.INVENTORY_REJECTED,
                status());
    }

    @Test
    void shouldCompleteShipmentCreation() {

        saga.process(reserved());
        saga.process(shipmentCreated());

        assertEquals(
                OrderStatus.SHIPMENT_CREATED,
                status());
    }

    @Test
    void shouldHandleOutOfOrderEvents() {

        saga.process(shipmentCreated());

        assertEquals(OrderStatus.CREATED, status());

        saga.process(reserved());

        assertEquals(
                OrderStatus.SHIPMENT_CREATED,
                status());
    }

    @Test
    void shouldIgnoreDuplicateEvent() {

        var event = reserved();

        saga.process(event);
        saga.process(event);

        assertEquals(1L, inboxCount());

        assertEquals(
                OrderStatus.INVENTORY_RESERVED,
                status());
    }

    @Test
    void shouldIgnoreRepeatedBusinessOutcome() {

        saga.process(reserved());
        saga.process(reserved());

        assertEquals(2L, inboxCount());

        assertEquals(
                OrderStatus.INVENTORY_RESERVED,
                status());
    }

    @Test
    void shouldRejectConflictingInventoryOutcome() {

        saga.process(reserved());

        assertThrows(
                IllegalStateException.class,
                () -> saga.process(rejected())
        );

        assertEquals(1L, inboxCount());

        assertEquals(
                OrderStatus.INVENTORY_RESERVED,
                status());
    }

    @Test
    void shouldRejectShipmentForRejectedOrder() {

        saga.process(rejected());

        assertThrows(
                IllegalStateException.class,
                () -> saga.process(shipmentCreated())
        );

        assertEquals(
                OrderStatus.INVENTORY_REJECTED,
                status());
    }

    @Test
    void shouldRejectCrossTenantEvent() {

        var event = EventEnvelope.create(
                EventType.INVENTORY_RESERVED,
                UUID.randomUUID(),
                orderId,
                orderId,
                null,
                "inventory-service",

                new InventoryReservedPayload(
                        orderId,
                        UUID.randomUUID(),
                        reservationId,
                        "SKU",
                        10
                )
        );

        assertThrows(
                IllegalStateException.class,
                () -> saga.process(event)
        );

        assertEquals(0L, inboxCount());
        assertEquals(OrderStatus.CREATED, status());
    }

    @Test
    void shouldRejectMismatchedProductDetails() {

        var event = EventEnvelope.create(
                EventType.INVENTORY_RESERVED,
                tenantId,
                orderId,
                orderId,
                null,
                "inventory-service",

                new InventoryReservedPayload(
                        orderId,
                        UUID.randomUUID(),
                        reservationId,
                        "WRONG-SKU",
                        10
                )
        );

        assertThrows(
                IllegalStateException.class,
                () -> saga.process(event)
        );

        assertEquals(0L, inboxCount());
        assertEquals(OrderStatus.CREATED, status());
    }


    @Autowired
    private OrderLifecycleService lifecycle;

    private void createShipmentSaga() {

        saga.process(reserved());
        saga.process(shipmentCreated());
    }

    private EventEnvelope<?> statusChanged(
            ShipmentEventStatus previous,
            ShipmentEventStatus current,
            long version) {

        return EventEnvelope.create(
                EventType.SHIPMENT_STATUS_CHANGED,
                tenantId,
                orderId,
                orderId,
                UUID.randomUUID(),
                "shipment-service",

                new ShipmentStatusChangedPayload(
                        orderId,
                        shipmentId,
                        previous,
                        current,
                        version
                )
        );
    }

    @Test
    void shouldSynchronizeDispatchedShipment() {

        createShipmentSaga();

        lifecycle.process(statusChanged(
                ShipmentEventStatus.READY_FOR_DISPATCH,
                ShipmentEventStatus.IN_TRANSIT,
                2
        ));

        assertEquals(OrderStatus.SHIPPED, status());
    }

    @Test
    void shouldSynchronizeDeliveredShipment() {

        createShipmentSaga();

        lifecycle.process(statusChanged(
                ShipmentEventStatus.OUT_FOR_DELIVERY,
                ShipmentEventStatus.DELIVERED,
                4
        ));

        assertEquals(OrderStatus.DELIVERED, status());
    }

    @Test
    void shouldIgnoreStaleShipmentStatus() {

        createShipmentSaga();

        lifecycle.process(statusChanged(
                ShipmentEventStatus.OUT_FOR_DELIVERY,
                ShipmentEventStatus.DELIVERED,
                4
        ));

        lifecycle.process(statusChanged(
                ShipmentEventStatus.READY_FOR_DISPATCH,
                ShipmentEventStatus.IN_TRANSIT,
                2
        ));

        assertEquals(OrderStatus.DELIVERED, status());
    }

    @Test
    void shouldRequestCompensationOnCancellation() {

        createShipmentSaga();

        lifecycle.process(statusChanged(
                ShipmentEventStatus.CREATED,
                ShipmentEventStatus.CANCELLED,
                1
        ));

        assertEquals(
                OrderStatus.SHIPMENT_CREATED,
                status()
        );

        assertEquals(
                1L,
                jdbc.queryForObject("""
                        SELECT COUNT(*)
                        FROM outbox_events
                        WHERE event_type =
                            'INVENTORY_RELEASE_REQUESTED'
                        """,
                        Long.class
                )
        );
    }

    @Test
    void shouldCompleteCompensationAfterInventoryRelease() {

        createShipmentSaga();

        lifecycle.process(statusChanged(
                ShipmentEventStatus.CREATED,
                ShipmentEventStatus.CANCELLED,
                1
        ));

        var released = EventEnvelope.create(
                EventType.INVENTORY_RELEASED,
                tenantId,
                orderId,
                orderId,
                UUID.randomUUID(),
                "inventory-service",

                new InventoryReleasedPayload(
                        orderId,
                        reservationId,
                        "SKU",
                        10
                )
        );

        lifecycle.process(released);
        lifecycle.process(released);

        assertEquals(OrderStatus.CANCELLED, status());

        assertEquals(
                "COMPLETED",
                jdbc.queryForObject("""
                        SELECT compensation_state
                        FROM order_sagas
                        WHERE tenant_id = ?
                          AND order_id = ?
                        """,
                        String.class,
                        tenantId,
                        orderId
                )
        );
    }

    @Test
    void shouldCompensateShipmentCreationFailure() {

        saga.process(reserved());

        var failed = EventEnvelope.create(
                EventType.SHIPMENT_CREATION_FAILED,
                tenantId,
                orderId,
                orderId,
                UUID.randomUUID(),
                "shipment-service",

                new ShipmentCreationFailedPayload(
                        orderId,
                        reservationId,
                        "SHIPMENT_CREATION_REJECTED"
                )
        );

        lifecycle.process(failed);

        assertEquals(
                "REQUESTED",
                jdbc.queryForObject("""
                        SELECT compensation_state
                        FROM order_sagas
                        WHERE tenant_id = ?
                          AND order_id = ?
                        """,
                        String.class,
                        tenantId,
                        orderId
                )
        );
    }

}