package com.euroflow.order.infrastructure.outbox;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.ActiveProfiles;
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
import com.euroflow.events.OrderCreatedPayload;
import com.euroflow.order.application.CreateOrderCommand;
import com.euroflow.order.application.OrderEventOutbox;
import com.euroflow.order.application.OrderService;
import com.euroflow.order.infrastructure.messaging.KafkaEventPublisher;

@Testcontainers
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.NONE,
        properties = {
                "euroflow.messaging.enabled=true",
                "euroflow.outbox.scheduling-enabled=false",
                "euroflow.outbox.max-attempts=3"
        }
)
@ActiveProfiles({"postgres", "test"})
class TransactionalOutboxIntegrationTest {

    @Container
    static final PostgreSQLContainer POSTGRES =
            new PostgreSQLContainer("postgres:17-alpine")
                    .withDatabaseName("outbox_test")
                    .withUsername("test")
                    .withPassword("test");

    @DynamicPropertySource
    static void databaseProperties(
            DynamicPropertyRegistry registry) {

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
    private OrderService orderService;

    @Autowired
    private OrderEventOutbox outbox;

    @Autowired
    private OutboxProcessor processor;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @MockitoBean
    private KafkaEventPublisher publisher;

    private final EventCodec codec = new EventCodec();

    private UUID tenantId;

    @BeforeEach
    void setUp() {

        jdbcTemplate.update("DELETE FROM outbox_events");
        jdbcTemplate.update("DELETE FROM order_sagas");
        jdbcTemplate.update("DELETE FROM orders");

        tenantId = UUID.randomUUID();

        reset(publisher);
    }

    private UUID createOrder() {

        return orderService.createOrder(
                new CreateOrderCommand(
                        tenantId,
                        "REF-001",
                        "SKU-001",
                        10
                )
        ).getId();
    }

    private UUID eventId() {

        return jdbcTemplate.queryForObject(
                "SELECT event_id FROM outbox_events",
                UUID.class
        );
    }

    private String status() {

        return jdbcTemplate.queryForObject(
                "SELECT status FROM outbox_events",
                String.class
        );
    }

    private int attempts() {

        return jdbcTemplate.queryForObject(
                "SELECT attempts FROM outbox_events",
                Integer.class
        );
    }

    private long orderCount() {

        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM orders",
                Long.class
        );
    }

    private long outboxCount() {

        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM outbox_events",
                Long.class
        );
    }

    private void makeRetryDue() {

        jdbcTemplate.update("""
                UPDATE outbox_events
                SET next_attempt_at = NOW()
                """);
    }

    private void simulateBrokerFailure() {

        when(publisher.publish(any()))
                .thenReturn(
                        CompletableFuture.failedFuture(
                                new IllegalStateException(
                                        "Broker unavailable")
                        )
                );
    }

    private void simulateBrokerSuccess() {

        when(publisher.publish(any()))
                .thenReturn(
                        CompletableFuture.completedFuture(null)
                );
    }

    @Test
    void shouldPersistOrderAndOutboxAtomically() {

        UUID orderId = createOrder();

        assertEquals(1L, orderCount());
        assertEquals(1L, outboxCount());
        assertEquals("PENDING", status());

        UUID aggregateId = jdbcTemplate.queryForObject(
                "SELECT aggregate_id FROM outbox_events",
                UUID.class
        );

        assertEquals(orderId, aggregateId);

        verifyNoInteractions(publisher);
    }

    @Test
    void shouldPreserveProductDetailsAfterReload() {

        UUID orderId = createOrder();

        var order = orderService.getOrder(
                orderId, tenantId).orElseThrow();

        assertEquals("SKU-001", order.getSku());
        assertEquals(10, order.getQuantity());
        assertTrue(order.hasProductDetails());
    }

    @Test
    void shouldPreserveEventPayloadAndTenantIdentity() {

        UUID orderId = createOrder();

        String json = jdbcTemplate.queryForObject(
                "SELECT payload FROM outbox_events",
                String.class
        );

        var event = codec.decode(json);

        assertEquals(eventId(), event.eventId());
        assertEquals(tenantId, event.tenantId());
        assertEquals(orderId, event.aggregateId());
        assertEquals(EventType.ORDER_CREATED, event.eventType());

        var payload =
                (OrderCreatedPayload) event.payload();

        assertEquals(orderId, payload.orderId());
        assertEquals("SKU-001", payload.sku());
        assertEquals(10, payload.quantity());
    }

    @Test
    void shouldRollbackOrderAndOutboxTogether() {

        var transaction =
                new TransactionTemplate(transactionManager);

        assertThrows(
                IllegalStateException.class,
                () -> transaction.executeWithoutResult(status -> {

                    createOrder();

                    assertEquals(1L, orderCount());
                    assertEquals(1L, outboxCount());

                    throw new IllegalStateException(
                            "Forced transaction rollback");
                })
        );

        assertEquals(0L, orderCount());
        assertEquals(0L, outboxCount());
    }

    @Test
    void shouldRejectOutboxAppendOutsideTransaction() {

        UUID orderId = UUID.randomUUID();

        var event = EventEnvelope.create(
                EventType.ORDER_CREATED,
                tenantId,
                orderId,
                orderId,
                null,
                "order-service",
                new OrderCreatedPayload(
                        orderId, "REF", "SKU", 1)
        );

        assertThrows(
                org.springframework.transaction
                        .IllegalTransactionStateException.class,
                () -> outbox.append(event)
        );

        assertEquals(0L, outboxCount());
    }

    @Test
    void shouldRollbackOrderWhenOutboxInsertFails() {

        jdbcTemplate.execute("""
                ALTER TABLE outbox_events
                ADD CONSTRAINT test_reject_outbox
                CHECK (event_type <> 'ORDER_CREATED')
                """);

        try {

            assertThrows(
                    RuntimeException.class,
                    this::createOrder
            );

            assertEquals(0L, orderCount());
            assertEquals(0L, outboxCount());

        } finally {

            jdbcTemplate.execute("""
                    ALTER TABLE outbox_events
                    DROP CONSTRAINT test_reject_outbox
                    """);
        }
    }

    @Test
    void shouldMarkSuccessfullyPublishedEvent() {

        createOrder();

        simulateBrokerSuccess();

        assertTrue(processor.processNext());

        assertEquals("PUBLISHED", status());
        assertEquals(1, attempts());

        Boolean published = jdbcTemplate.queryForObject(
                """
                SELECT published_at IS NOT NULL
                FROM outbox_events
                """,
                Boolean.class
        );

        assertTrue(published);

        verify(publisher, times(1)).publish(any());
    }

    @Test
    void shouldScheduleRetryAfterBrokerFailure() {

        createOrder();

        simulateBrokerFailure();

        assertTrue(processor.processNext());

        assertEquals("PENDING", status());
        assertEquals(1, attempts());

        Boolean retryScheduled = jdbcTemplate.queryForObject(
                """
                SELECT next_attempt_at > NOW()
                FROM outbox_events
                """,
                Boolean.class
        );

        assertTrue(retryScheduled);
    }

    @Test
    void shouldNotProcessEventBeforeRetryIsDue() {

        createOrder();

        simulateBrokerFailure();

        assertTrue(processor.processNext());
        assertFalse(processor.processNext());

        verify(publisher, times(1)).publish(any());
    }

    @Test
    void shouldMarkFailedAfterRetryExhaustion() {

        createOrder();

        simulateBrokerFailure();

        for (int i = 0; i < 3; i++) {

            makeRetryDue();

            assertTrue(processor.processNext());
        }

        assertEquals("FAILED", status());
        assertEquals(3, attempts());

        makeRetryDue();

        assertFalse(processor.processNext());

        verify(publisher, times(3)).publish(any());
    }

    @Test
    void shouldRecoverAfterTemporaryBrokerFailure() {

        createOrder();

        simulateBrokerFailure();

        processor.processNext();

        assertEquals("PENDING", status());

        simulateBrokerSuccess();

        makeRetryDue();

        assertTrue(processor.processNext());

        assertEquals("PUBLISHED", status());
        assertEquals(2, attempts());
    }

    @Test
    void shouldPreserveEventIdentityAcrossRetries() {

        createOrder();

        UUID originalEventId = eventId();

        simulateBrokerFailure();

        processor.processNext();

        simulateBrokerSuccess();

        makeRetryDue();

        processor.processNext();

        ArgumentCaptor<EventEnvelope<?>> captor =
                ArgumentCaptor.captor();

        verify(publisher, times(2))
                .publish(captor.capture());

        for (var event : captor.getAllValues()) {

            assertEquals(
                    originalEventId,
                    event.eventId());
        }

        assertEquals(
                captor.getAllValues().get(0),
                captor.getAllValues().get(1)
        );
    }

    @Test
    void shouldNotRepublishCompletedEvent() {

        createOrder();

        simulateBrokerSuccess();

        assertTrue(processor.processNext());
        assertFalse(processor.processNext());

        verify(publisher, times(1)).publish(any());
    }

    @Test
    void shouldReturnFalseWhenOutboxIsEmpty() {

        assertFalse(processor.processNext());

        verifyNoInteractions(publisher);
    }

    @Test
    void shouldSkipEventLockedByAnotherProcessor()
            throws Exception {

        createOrder();

        CountDownLatch publishingStarted =
                new CountDownLatch(1);

        var brokerAcknowledgement =
                new CompletableFuture<
                        org.springframework.kafka.support
                                .SendResult<String, String>>();

        when(publisher.publish(any()))
                .thenAnswer(invocation -> {

                    publishingStarted.countDown();

                    return brokerAcknowledgement;
                });

        try (var executor =
                     Executors.newFixedThreadPool(2)) {

            var first =
                    executor.submit(processor::processNext);

            try {

                assertTrue(
                        publishingStarted.await(
                                5, TimeUnit.SECONDS));

                var second =
                        executor.submit(processor::processNext);

                assertFalse(
                        second.get(5, TimeUnit.SECONDS));

            } finally {

                brokerAcknowledgement.complete(null);
            }

            assertTrue(
                    first.get(5, TimeUnit.SECONDS));
        }

        assertEquals("PUBLISHED", status());

        verify(publisher, times(1)).publish(any());
    }

    @Test
    void shouldNotCreateOutboxEventForLegacyOrder() {

        orderService.createOrder(
                new CreateOrderCommand(
                        tenantId, "LEGACY-REF"));

        assertEquals(1L, orderCount());
        assertEquals(0L, outboxCount());
    }
}
