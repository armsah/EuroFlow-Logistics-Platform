package com.euroflow.order.infrastructure.outbox;

import com.euroflow.events.EventCodec;
import com.euroflow.events.EventTopics;
import com.euroflow.events.EventType;
import com.euroflow.events.OrderCreatedPayload;
import com.euroflow.order.application.CreateOrderCommand;
import com.euroflow.order.application.OrderService;

import org.apache.kafka.clients.admin.Admin;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;

import org.junit.jupiter.api.BeforeAll;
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
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Testcontainers
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.NONE,
        properties = {
                "euroflow.messaging.enabled=true",
                "euroflow.outbox.scheduling-enabled=false",
                "spring.kafka.listener.auto-startup=false"
        }
)
@ActiveProfiles({"postgres", "test"})
class OutboxKafkaIntegrationTest {

    @Container
    static final PostgreSQLContainer POSTGRES =
            new PostgreSQLContainer("postgres:17-alpine")
                    .withDatabaseName("outbox_kafka_test")
                    .withUsername("test")
                    .withPassword("test");

    @Container
    static final KafkaContainer KAFKA =
            new KafkaContainer(
                    DockerImageName.parse("apache/kafka:4.1.1")
            );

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

        registry.add(
                "spring.kafka.bootstrap-servers",
                KAFKA::getBootstrapServers);
    }

    @BeforeAll
    static void createTopics() throws Exception {

        try (Admin admin = Admin.create(Map.of(
                "bootstrap.servers",
                KAFKA.getBootstrapServers()
        ))) {

            admin.createTopics(List.of(
                    new NewTopic(
                            EventTopics.ORDER_CREATED,
                            3,
                            (short) 1
                    )
            )).all().get(30, TimeUnit.SECONDS);
        }
    }

    @Autowired
    private OrderService orderService;

    @Autowired
    private OutboxProcessor processor;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    private final EventCodec codec = new EventCodec();

    @Test
    void shouldPublishPersistedOrderEventToRealKafka()
            throws Exception {

        UUID tenantId = UUID.randomUUID();

        var order = orderService.createOrder(
                new CreateOrderCommand(
                        tenantId,
                        "REF-KAFKA-001",
                        "SKU-KAFKA-001",
                        25
                )
        );

        UUID eventId = jdbcTemplate.queryForObject(
                """
                SELECT event_id
                FROM outbox_events
                WHERE aggregate_id = ?
                """,
                UUID.class,
                order.getId()
        );

        String pendingStatus = jdbcTemplate.queryForObject(
                """
                SELECT status
                FROM outbox_events
                WHERE event_id = ?
                """,
                String.class,
                eventId
        );

        assertEquals("PENDING", pendingStatus);

        assertTrue(processor.processNext());

        String publishedStatus = jdbcTemplate.queryForObject(
                """
                SELECT status
                FROM outbox_events
                WHERE event_id = ?
                """,
                String.class,
                eventId
        );

        assertEquals("PUBLISHED", publishedStatus);

        Map<String, Object> consumerProperties = Map.of(
                "bootstrap.servers",
                KAFKA.getBootstrapServers(),

                "group.id",
                "outbox-test-" + UUID.randomUUID(),

                "auto.offset.reset",
                "earliest",

                "enable.auto.commit",
                false,

                "isolation.level",
                "read_committed"
        );

        try (var consumer = new KafkaConsumer<String, String>(
                consumerProperties,
                new StringDeserializer(),
                new StringDeserializer()
        )) {

            consumer.subscribe(
                    List.of(EventTopics.ORDER_CREATED));

            Instant deadline =
                    Instant.now().plusSeconds(30);

            boolean received = false;

            while (Instant.now().isBefore(deadline)
                    && !received) {

                var records = consumer.poll(
                        Duration.ofMillis(500));

                for (var record : records) {

                    var event = codec.decode(
                            record.topic(),
                            record.key(),
                            record.value()
                    );

                    if (!eventId.equals(event.eventId())) {
                        continue;
                    }

                    assertEquals(
                            EventType.ORDER_CREATED,
                            event.eventType());

                    assertEquals(
                            tenantId,
                            event.tenantId());

                    assertEquals(
                            order.getId(),
                            event.aggregateId());

                    assertEquals(
                            order.getId(),
                            event.correlationId());

                    assertEquals(
                            tenantId + ":" + order.getId(),
                            record.key());

                    var payload =
                            (OrderCreatedPayload) event.payload();

                    assertEquals(
                            order.getId(),
                            payload.orderId());

                    assertEquals(
                            "REF-KAFKA-001",
                            payload.customerReference());

                    assertEquals(
                            "SKU-KAFKA-001",
                            payload.sku());

                    assertEquals(
                            25,
                            payload.quantity());

                    received = true;
                    break;
                }
            }

            assertTrue(
                    received,
                    "Persisted outbox event was not received from Kafka");
        }

        assertFalse(processor.processNext());

        Integer attempts = jdbcTemplate.queryForObject(
                """
                SELECT attempts
                FROM outbox_events
                WHERE event_id = ?
                """,
                Integer.class,
                eventId
        );

        assertEquals(1, attempts);
    }
}
