package com.euroflow.order.infrastructure.messaging;

import com.euroflow.events.EventCodec;
import com.euroflow.events.EventEnvelope;
import com.euroflow.events.EventTopics;
import com.euroflow.events.EventType;
import com.euroflow.events.OrderCreatedPayload;

import org.apache.kafka.clients.admin.Admin;
import org.apache.kafka.clients.admin.AdminClientConfig;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.apache.kafka.common.serialization.StringSerializer;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaTemplate;

import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.utility.DockerImageName;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

@Testcontainers
class KafkaMessagingIntegrationTest {

    @Container
    static final KafkaContainer KAFKA =
            new KafkaContainer(
                    DockerImageName.parse("apache/kafka:4.1.1")
            );

    private final EventCodec codec = new EventCodec();

    @BeforeAll
    static void createTopics() throws Exception {

        try (Admin admin = Admin.create(Map.of(
                AdminClientConfig.BOOTSTRAP_SERVERS_CONFIG,
                KAFKA.getBootstrapServers()
        ))) {

            List<NewTopic> topics = new ArrayList<>();

            for (String topic : EventTopics.all()) {

                topics.add(new NewTopic(
                        topic, 3, (short) 1));

                topics.add(new NewTopic(
                        topic + EventTopics.DEAD_LETTER_SUFFIX,
                        3, (short) 1));
            }

            admin.createTopics(topics)
                    .all()
                    .get(30, TimeUnit.SECONDS);
        }
    }

    private DefaultKafkaProducerFactory<String, String>
    producerFactory() {

        return new DefaultKafkaProducerFactory<>(Map.of(
                ProducerConfig.BOOTSTRAP_SERVERS_CONFIG,
                KAFKA.getBootstrapServers(),

                ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG,
                StringSerializer.class,

                ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG,
                StringSerializer.class,

                ProducerConfig.ACKS_CONFIG,
                "all",

                ProducerConfig.ENABLE_IDEMPOTENCE_CONFIG,
                true
        ));
    }

    private KafkaConsumer<String, String> consumer() {

        return new KafkaConsumer<>(Map.of(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG,
                KAFKA.getBootstrapServers(),

                ConsumerConfig.GROUP_ID_CONFIG,
                "test-" + UUID.randomUUID(),

                ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG,
                StringDeserializer.class,

                ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG,
                StringDeserializer.class,

                ConsumerConfig.AUTO_OFFSET_RESET_CONFIG,
                "earliest",

                ConsumerConfig.ENABLE_AUTO_COMMIT_CONFIG,
                false,

                ConsumerConfig.ISOLATION_LEVEL_CONFIG,
                "read_committed"
        ));
    }

    private EventEnvelope<OrderCreatedPayload> event(
            UUID tenantId,
            UUID orderId) {

        return EventEnvelope.create(
                EventType.ORDER_CREATED,
                tenantId,
                orderId,
                orderId,
                null,
                "order-service",
                new OrderCreatedPayload(
                        orderId, "REF-001", "SKU-001", 10)
        );
    }

    @Test
    void shouldProvisionAllBusinessAndDeadLetterTopics()
            throws Exception {

        try (Admin admin = Admin.create(Map.of(
                AdminClientConfig.BOOTSTRAP_SERVERS_CONFIG,
                KAFKA.getBootstrapServers()
        ))) {

            var topics = admin.listTopics()
                    .names()
                    .get(30, TimeUnit.SECONDS);

            for (String topic : EventTopics.all()) {

                assertTrue(topics.contains(topic));

                assertTrue(topics.contains(
                        topic + EventTopics.DEAD_LETTER_SUFFIX));
            }
        }
    }

    @Test
    void shouldPublishAndConsumeOrderCreatedEvent()
            throws Exception {

        var factory = producerFactory();

        try (var consumer = consumer()) {

            var publisher = new KafkaEventPublisher(
                    new KafkaTemplate<>(factory));

            var original = event(
                    UUID.randomUUID(),
                    UUID.randomUUID());

            consumer.subscribe(
                    List.of(EventTopics.ORDER_CREATED));

            var result = publisher.publish(original)
                    .get(30, TimeUnit.SECONDS);

            assertEquals(
                    EventTopics.ORDER_CREATED,
                    result.getRecordMetadata().topic());

            ConsumerRecord<String, String> received =
                    awaitEvent(consumer, original.eventId());

            assertEquals(
                    original.partitionKey(),
                    received.key());

            assertEquals(
                    original,
                    codec.decode(
                            received.topic(),
                            received.key(),
                            received.value()));

            consumer.commitSync();

        } finally {
            factory.destroy();
        }
    }

    @Test
    void shouldRouteSameOrderToSamePartition()
            throws Exception {

        var factory = producerFactory();

        try {

            var publisher = new KafkaEventPublisher(
                    new KafkaTemplate<>(factory));

            UUID tenantId = UUID.randomUUID();
            UUID orderId = UUID.randomUUID();

            var first = publisher.publish(
                    event(tenantId, orderId))
                    .get(30, TimeUnit.SECONDS)
                    .getRecordMetadata();

            var second = publisher.publish(
                    event(tenantId, orderId))
                    .get(30, TimeUnit.SECONDS)
                    .getRecordMetadata();

            assertEquals(
                    first.partition(),
                    second.partition());

            assertTrue(second.offset() > first.offset());

        } finally {
            factory.destroy();
        }
    }

    @Test
    void shouldPreserveTenantIdentityAcrossKafka()
            throws Exception {

        var factory = producerFactory();

        try (var consumer = consumer()) {

            var publisher = new KafkaEventPublisher(
                    new KafkaTemplate<>(factory));

            UUID tenantId = UUID.randomUUID();

            var original = event(
                    tenantId, UUID.randomUUID());

            consumer.subscribe(
                    List.of(EventTopics.ORDER_CREATED));

            publisher.publish(original)
                    .get(30, TimeUnit.SECONDS);

            var received =
                    awaitEvent(consumer, original.eventId());

            var decoded = codec.decode(
                    received.topic(),
                    received.key(),
                    received.value());

            assertEquals(tenantId, decoded.tenantId());

            assertEquals(
                    original.aggregateId(),
                    decoded.aggregateId());

            assertEquals(
                    original.correlationId(),
                    decoded.correlationId());

        } finally {
            factory.destroy();
        }
    }

    private ConsumerRecord<String, String> awaitEvent(
            KafkaConsumer<String, String> consumer,
            UUID eventId) {

        long deadline = System.nanoTime()
                + Duration.ofSeconds(30).toNanos();

        while (System.nanoTime() < deadline) {

            var records = consumer.poll(
                    Duration.ofMillis(500));

            for (var record : records) {

                var decoded = codec.decode(
                        record.topic(),
                        record.key(),
                        record.value());

                if (decoded.eventId().equals(eventId)) {
                    return record;
                }
            }
        }

        return fail("Expected Kafka event was not received");
    }
}
