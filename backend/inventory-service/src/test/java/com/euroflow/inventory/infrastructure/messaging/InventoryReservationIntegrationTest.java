package com.euroflow.inventory.infrastructure.messaging;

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
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import com.euroflow.events.EventCodec;
import com.euroflow.events.EventEnvelope;
import com.euroflow.events.EventType;
import com.euroflow.events.InventoryRejectedPayload;
import com.euroflow.events.InventoryReleaseRequestedPayload;
import com.euroflow.events.OrderCreatedPayload;
import com.euroflow.events.ShipmentEventStatus;
import com.euroflow.events.ShipmentStatusChangedPayload;

import com.euroflow.inventory.application.CreateInventoryItemCommand;
import com.euroflow.inventory.application.InventoryCompensationService;
import com.euroflow.inventory.application.InventoryReservationService;
import com.euroflow.inventory.application.InventoryService;

@Testcontainers
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.NONE,
        properties = {
                "euroflow.messaging.enabled=false",
                "euroflow.outbox.scheduling-enabled=false"
        }
)
class InventoryReservationIntegrationTest {

    @Container
    static final PostgreSQLContainer POSTGRES =
            new PostgreSQLContainer("postgres:17-alpine")
                    .withDatabaseName("reservation_test")
                    .withUsername("test")
                    .withPassword("test");

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {

        registry.add(
                "spring.datasource.url",
                POSTGRES::getJdbcUrl);

        registry.add(
                "spring.datasource.username",
                POSTGRES::getUsername);

        registry.add(
                "spring.datasource.password",
                POSTGRES::getPassword);
    }

    @Autowired
    private InventoryService inventoryService;

    @Autowired
    private InventoryReservationService reservationService;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    private UUID tenantId;
    private final EventCodec codec = new EventCodec();

    @BeforeEach
    void setUp() {

        jdbc.update("DELETE FROM outbox_events");
        jdbc.update("DELETE FROM inbox_events");
        jdbc.update("DELETE FROM inventory_order_decisions");
        jdbc.update("DELETE FROM inventory_reservations");
        jdbc.update("DELETE FROM inventory_items");

        tenantId = UUID.randomUUID();

        inventoryService.createItem(
                new CreateInventoryItemCommand(
                        tenantId, "SKU-001", 100));
    }

    private EventEnvelope<OrderCreatedPayload> event(
            UUID tenant,
            UUID orderId,
            String sku,
            int quantity) {

        return EventEnvelope.create(
                EventType.ORDER_CREATED,
                tenant,
                orderId,
                orderId,
                null,
                "order-service",

                new OrderCreatedPayload(
                        orderId, "REF-001", sku, quantity)
        );
    }

    private EventEnvelope<OrderCreatedPayload> event(
            int quantity) {

        return event(
                tenantId,
                UUID.randomUUID(),
                "SKU-001",
                quantity
        );
    }

    private long count(String table) {

        return jdbc.queryForObject(
                "SELECT COUNT(*) FROM " + table,
                Long.class
        );
    }

    private int reservedQuantity() {

        return inventoryService.getItemBySku(
                tenantId, "SKU-001"
        ).orElseThrow().getReservedQuantity();
    }

    private EventEnvelope<?> response() {

        return codec.decode(jdbc.queryForObject(
                "SELECT payload FROM outbox_events",
                String.class
        ));
    }

    @Test
    void shouldReserveInventoryAndPersistResponse() {

        var event = event(25);

        reservationService.processOrderCreated(event);

        assertEquals(25, reservedQuantity());
        assertEquals(1L, count("inventory_reservations"));
        assertEquals(1L, count("inbox_events"));
        assertEquals(1L, count("outbox_events"));

        var response = response();

        assertEquals(
                EventType.INVENTORY_RESERVED,
                response.eventType());

        assertEquals(event.eventId(), response.causationId());
        assertEquals(event.correlationId(), response.correlationId());
        assertEquals(tenantId, response.tenantId());
    }

    @Test
    void shouldIgnoreDuplicateEvent() {

        var event = event(20);

        reservationService.processOrderCreated(event);
        reservationService.processOrderCreated(event);

        assertEquals(20, reservedQuantity());
        assertEquals(1L, count("inventory_reservations"));
        assertEquals(1L, count("inbox_events"));
        assertEquals(1L, count("outbox_events"));
    }

    @Test
    void shouldIgnoreDuplicateOrderWithDifferentEventId() {

        UUID orderId = UUID.randomUUID();

        reservationService.processOrderCreated(
                event(tenantId, orderId, "SKU-001", 20));

        reservationService.processOrderCreated(
                event(tenantId, orderId, "SKU-001", 20));

        assertEquals(20, reservedQuantity());
        assertEquals(1L, count("inventory_reservations"));
        assertEquals(2L, count("inbox_events"));
        assertEquals(1L, count("outbox_events"));
    }

    @Test
    void shouldRejectInsufficientStock() {

        reservationService.processOrderCreated(event(101));

        assertEquals(0, reservedQuantity());
        assertEquals(0L, count("inventory_reservations"));

        assertEquals(
                EventType.INVENTORY_REJECTED,
                response().eventType());

        var payload =
                (InventoryRejectedPayload) response().payload();

        assertEquals("INSUFFICIENT_STOCK", payload.reason());
    }

    @Test
    void shouldRejectUnknownSku() {

        reservationService.processOrderCreated(
                event(
                        tenantId,
                        UUID.randomUUID(),
                        "UNKNOWN",
                        10
                )
        );

        assertEquals(0, reservedQuantity());

        var payload =
                (InventoryRejectedPayload) response().payload();

        assertEquals("SKU_NOT_FOUND", payload.reason());
    }

    @Test
    void shouldEnforceTenantIsolation() {

        reservationService.processOrderCreated(
                event(
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        "SKU-001",
                        10
                )
        );

        assertEquals(0, reservedQuantity());
        assertEquals(0L, count("inventory_reservations"));

        assertEquals(
                EventType.INVENTORY_REJECTED,
                response().eventType());
    }

    @Test
    void shouldReserveAllAvailableStock() {

        reservationService.processOrderCreated(event(100));

        assertEquals(100, reservedQuantity());
        assertEquals(1L, count("inventory_reservations"));
    }

    @Test
    void shouldPreventOverselling() {

        reservationService.processOrderCreated(event(70));
        reservationService.processOrderCreated(event(40));

        assertEquals(70, reservedQuantity());
        assertEquals(1L, count("inventory_reservations"));
        assertEquals(2L, count("outbox_events"));
    }

    @Test
    void shouldRollbackAllChangesTogether() {

        var transaction =
                new TransactionTemplate(transactionManager);

        var event = event(25);

        assertThrows(
                IllegalStateException.class,
                () -> transaction.executeWithoutResult(status -> {

                    reservationService.processOrderCreated(event);

                    throw new IllegalStateException(
                            "Forced rollback");
                })
        );

        assertEquals(0, reservedQuantity());
        assertEquals(0L, count("inventory_reservations"));
        assertEquals(0L, count("inventory_order_decisions"));
        assertEquals(0L, count("inbox_events"));
        assertEquals(0L, count("outbox_events"));

        reservationService.processOrderCreated(event);

        assertEquals(25, reservedQuantity());
        assertEquals(1L, count("outbox_events"));
    }

    @Test
    void shouldRollbackWhenOutboxInsertFails() {

        jdbc.execute("""
                ALTER TABLE outbox_events
                ADD CONSTRAINT test_reject_outbox
                CHECK (event_type <> 'INVENTORY_RESERVED')
                """);

        try {

            assertThrows(
                    RuntimeException.class,
                    () -> reservationService.processOrderCreated(
                            event(20))
            );

            assertEquals(0, reservedQuantity());
            assertEquals(0L, count("inventory_reservations"));
            assertEquals(0L, count("inventory_order_decisions"));
            assertEquals(0L, count("inbox_events"));
            assertEquals(0L, count("outbox_events"));

        } finally {

            jdbc.execute("""
                    ALTER TABLE outbox_events
                    DROP CONSTRAINT test_reject_outbox
                    """);
        }
    }

    @Test
    void shouldPreserveRejectedDecisionOnDuplicateOrder() {

        UUID orderId = UUID.randomUUID();

        reservationService.processOrderCreated(
                event(tenantId, orderId, "SKU-001", 150));

        inventoryService.replenish(
                tenantId, "SKU-001", 100);

        reservationService.processOrderCreated(
                event(tenantId, orderId, "SKU-001", 150));

        assertEquals(0, reservedQuantity());
        assertEquals(1L, count("outbox_events"));

        assertEquals(
                EventType.INVENTORY_REJECTED,
                response().eventType());
    }


    @Autowired
    private InventoryCompensationService compensation;

    @Test
    void shouldReleaseReservationExactlyOnce() {

        UUID orderId = UUID.randomUUID();

        var created = EventEnvelope.create(
                EventType.ORDER_CREATED,
                tenantId,
                orderId,
                orderId,
                null,
                "order-service",

                new OrderCreatedPayload(
                        orderId,
                        "REF-002",
                        "SKU-001",
                        25
                )
        );

        reservationService.processOrderCreated(created);

        UUID reservationId = jdbc.queryForObject("""
                SELECT id
                FROM inventory_reservations
                WHERE tenant_id = ?
                  AND order_id = ?
                """,
                UUID.class,
                tenantId,
                orderId
        );

        var release = EventEnvelope.create(
                EventType.INVENTORY_RELEASE_REQUESTED,
                tenantId,
                orderId,
                orderId,
                created.eventId(),
                "order-service",

                new InventoryReleaseRequestedPayload(
                        orderId,
                        reservationId,
                        "SHIPMENT_CANCELLED"
                )
        );

        compensation.process(release);
        compensation.process(release);

        var item = inventoryService.getItemBySku(
                tenantId,
                "SKU-001"
        ).orElseThrow();

        assertEquals(100, item.getTotalQuantity());
        assertEquals(0, item.getReservedQuantity());
        assertEquals(100, item.getAvailableQuantity());

        assertEquals(
                "RELEASED",
                jdbc.queryForObject("""
                        SELECT status
                        FROM inventory_reservations
                        WHERE id = ?
                        """,
                        String.class,
                        reservationId
                )
        );

        assertEquals(
                1L,
                jdbc.queryForObject("""
                        SELECT COUNT(*)
                        FROM outbox_events
                        WHERE event_type = 'INVENTORY_RELEASED'
                        """,
                        Long.class
                )
        );
    }

    @Test
    void shouldConsumeReservationExactlyOnce() {

        UUID orderId = UUID.randomUUID();

        var created = EventEnvelope.create(
                EventType.ORDER_CREATED,
                tenantId,
                orderId,
                orderId,
                null,
                "order-service",

                new OrderCreatedPayload(
                        orderId,
                        "REF-003",
                        "SKU-001",
                        25
                )
        );

        reservationService.processOrderCreated(created);

        var dispatched = EventEnvelope.create(
                EventType.SHIPMENT_STATUS_CHANGED,
                tenantId,
                orderId,
                orderId,
                null,
                "shipment-service",

                new ShipmentStatusChangedPayload(
                        orderId,
                        UUID.randomUUID(),
                        ShipmentEventStatus.READY_FOR_DISPATCH,
                        ShipmentEventStatus.IN_TRANSIT,
                        2
                )
        );

        compensation.process(dispatched);
        compensation.process(dispatched);

        var item = inventoryService.getItemBySku(
                tenantId,
                "SKU-001"
        ).orElseThrow();

        assertEquals(75, item.getTotalQuantity());
        assertEquals(0, item.getReservedQuantity());
        assertEquals(75, item.getAvailableQuantity());

        assertEquals(
                "CONSUMED",
                jdbc.queryForObject("""
                        SELECT status
                        FROM inventory_reservations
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
