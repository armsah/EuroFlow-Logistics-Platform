package com.euroflow.shipment.application;

import com.euroflow.events.EventCodec;
import com.euroflow.events.EventEnvelope;
import com.euroflow.events.EventType;
import com.euroflow.events.InventoryReservedPayload;
import com.euroflow.events.ShipmentCreatedPayload;
import com.euroflow.events.ShipmentEventStatus;
import com.euroflow.events.ShipmentStatusChangedPayload;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;


@Testcontainers
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.NONE,
        properties = {
                "euroflow.messaging.enabled=false",
                "euroflow.outbox.scheduling-enabled=false"
        }
)
class ShipmentEventIntegrationTest {

    @Container
    static final PostgreSQLContainer POSTGRES =
            new PostgreSQLContainer("postgres:17-alpine")
                    .withDatabaseName("shipment_event_test")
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
    private ShipmentEventService service;

    @Autowired
    private ShipmentService shipments;

    @Autowired
    private JdbcTemplate jdbc;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    private final EventCodec codec = new EventCodec();

    private UUID tenantId;
    private UUID orderId;
    private UUID reservationId;

    @BeforeEach
    void setUp() {

        jdbc.update("DELETE FROM inbox_events");
        jdbc.update("DELETE FROM outbox_events");
        jdbc.update("DELETE FROM shipments");

        tenantId = UUID.randomUUID();
        orderId = UUID.randomUUID();
        reservationId = UUID.randomUUID();
    }

    private EventEnvelope<?> event() {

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

    private long count(String table) {

        return jdbc.queryForObject(
                "SELECT COUNT(*) FROM " + table,
                Long.class
        );
    }

    @Test
    void shouldCreateShipmentAndOutboxEvent() {

        var event = event();

        service.processInventoryReserved(event);

        var shipment = shipments.getShipmentByOrder(
                tenantId, orderId
        ).orElseThrow();

        assertEquals(1L, count("shipments"));
        assertEquals(1L, count("inbox_events"));
        assertEquals(1L, count("outbox_events"));

        var response = codec.decode(
                jdbc.queryForObject(
                        "SELECT payload FROM outbox_events",
                        String.class
                )
        );

        assertEquals(
                EventType.SHIPMENT_CREATED,
                response.eventType());

        assertEquals(event.eventId(), response.causationId());
        assertEquals(tenantId, response.tenantId());
        assertEquals(orderId, response.correlationId());

        var payload =
                (ShipmentCreatedPayload) response.payload();

        assertEquals(shipment.getId(), payload.shipmentId());

        assertEquals(
                shipment.getTrackingNumber(),
                payload.trackingNumber());
    }

    @Test
    void shouldIgnoreDuplicateEvent() {

        var event = event();

        service.processInventoryReserved(event);
        service.processInventoryReserved(event);

        assertEquals(1L, count("shipments"));
        assertEquals(1L, count("inbox_events"));
        assertEquals(1L, count("outbox_events"));
    }

    @Test
    void shouldPreventDuplicateShipmentForSameOrder() {

        service.processInventoryReserved(event());
        service.processInventoryReserved(event());

        assertEquals(1L, count("shipments"));
        assertEquals(2L, count("inbox_events"));
        assertEquals(1L, count("outbox_events"));
    }

    @Test
    void shouldIsolateTenants() {

        service.processInventoryReserved(event());

        tenantId = UUID.randomUUID();

        service.processInventoryReserved(event());

        assertEquals(2L, count("shipments"));
        assertEquals(2L, count("outbox_events"));
    }

    @Test
    void shouldRollbackShipmentWhenOutboxFails() {

        jdbc.execute("""
                ALTER TABLE outbox_events
                ADD CONSTRAINT test_reject_shipment_event
                CHECK (event_type <> 'SHIPMENT_CREATED')
                """);

        try {

            assertThrows(
                    RuntimeException.class,
                    () -> service.processInventoryReserved(event())
            );

            assertEquals(0L, count("shipments"));
            assertEquals(0L, count("inbox_events"));
            assertEquals(0L, count("outbox_events"));

        } finally {

            jdbc.execute("""
                    ALTER TABLE outbox_events
                    DROP CONSTRAINT test_reject_shipment_event
                    """);
        }
    }


    @Autowired
    private ShipmentLifecycleService lifecycle;

    @Test
    void shouldPublishShipmentStatusChanged() {

        service.processInventoryReserved(event());

        var shipment = shipments.getShipmentByOrder(
                tenantId,
                orderId
        ).orElseThrow();

        lifecycle.executeAction(
                tenantId,
                shipment.getId(),
                ShipmentAction.PREPARE
        );

        var response = codec.decode(
                jdbc.queryForObject("""
                        SELECT payload
                        FROM outbox_events
                        WHERE event_type =
                            'SHIPMENT_STATUS_CHANGED'
                        """,
                        String.class
                )
        );

        var payload =
                (ShipmentStatusChangedPayload)
                        response.payload();

        assertEquals(
                ShipmentEventStatus.CREATED,
                payload.previousStatus()
        );

        assertEquals(
                ShipmentEventStatus.READY_FOR_DISPATCH,
                payload.currentStatus()
        );

        assertEquals(
                1L,
                payload.shipmentVersion()
        );
    }

    @Test
    void shouldRollbackLifecycleWhenOutboxFails() {

        service.processInventoryReserved(event());

        var shipment = shipments.getShipmentByOrder(
                tenantId,
                orderId
        ).orElseThrow();

        jdbc.execute("""
                ALTER TABLE outbox_events
                ADD CONSTRAINT test_reject_status_event
                CHECK (
                    event_type <> 'SHIPMENT_STATUS_CHANGED'
                )
                """);

        try {

            assertThrows(
                    RuntimeException.class,
                    () -> lifecycle.executeAction(
                            tenantId,
                            shipment.getId(),
                            ShipmentAction.PREPARE
                    )
            );

            var current = shipments.getShipment(
                    tenantId,
                    shipment.getId()
            ).orElseThrow();

            assertEquals(
                    "CREATED",
                    current.getStatus().name()
            );

        } finally {

            jdbc.execute("""
                    ALTER TABLE outbox_events
                    DROP CONSTRAINT test_reject_status_event
                    """);
        }
    }

}
