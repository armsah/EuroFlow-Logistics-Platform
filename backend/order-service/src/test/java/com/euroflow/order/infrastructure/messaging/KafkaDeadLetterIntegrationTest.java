package com.euroflow.order.infrastructure.messaging;

import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import org.apache.kafka.clients.admin.AdminClient;
import org.apache.kafka.clients.admin.AdminClientConfig;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.apache.kafka.common.serialization.StringSerializer;

import org.junit.jupiter.api.Test;

import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.ContainerProperties;
import org.springframework.kafka.listener.KafkaMessageListenerContainer;
import org.springframework.kafka.listener.MessageListener;

import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.utility.DockerImageName;

@Testcontainers
class KafkaDeadLetterIntegrationTest {

    @Container
    static final KafkaContainer KAFKA =
            new KafkaContainer(
                    DockerImageName.parse(
                            "apache/kafka:4.1.1")
            );

    @Test
    void shouldRetryAndPublishToDeadLetterTopic()
            throws Exception {

        String topic = "test.retry." + UUID.randomUUID();

        String deadLetterTopic = topic + ".DLT";

        createTopics(topic, deadLetterTopic);

        var producerFactory =
                new DefaultKafkaProducerFactory<String, String>(
                        producerProperties()
                );

        var template =
                new KafkaTemplate<String, String>(
                        producerFactory
                );

        var consumerFactory =
                new DefaultKafkaConsumerFactory<String, String>(
                        consumerProperties(
                                "retry-test-" + UUID.randomUUID())
                );

        var properties = new ContainerProperties(topic);

        properties.setAckMode(
                ContainerProperties.AckMode.RECORD
        );

        var attempts = new AtomicInteger();

        properties.setMessageListener(
                (MessageListener<String, String>) record -> {

                    attempts.incrementAndGet();

                    throw new IllegalStateException(
                            "Forced processing failure");
                }
        );

        var container =
                new KafkaMessageListenerContainer<>(
                        consumerFactory,
                        properties
                );

        container.setCommonErrorHandler(
                new KafkaConsumerConfiguration()
                        .kafkaErrorHandler(
                                template,
                                100L,
                                2L
                        )
        );

        try (
                var deadLetterConsumer =
                        new KafkaConsumer<String, String>(
                                consumerProperties(
                                        "dlt-test-"
                                                + UUID.randomUUID())
                        )
        ) {

            deadLetterConsumer.subscribe(
                    List.of(deadLetterTopic)
            );

            container.start();

            template.send(
                    topic,
                    "test-key",
                    "test-payload"
            ).get(20, TimeUnit.SECONDS);

            var deadline =
                    System.nanoTime()
                            + Duration.ofSeconds(60).toNanos();

            ConsumerRecord<String, String> recovered = null;

            while (System.nanoTime() < deadline
                    && recovered == null) {

                var records = deadLetterConsumer.poll(
                        Duration.ofMillis(500)
                );

                for (var record : records) {

                    recovered = record;
                    break;
                }
            }

            assertNotNull(recovered);

            assertEquals(
                    "test-key",
                    recovered.key()
            );

            assertEquals(
                    "test-payload",
                    recovered.value()
            );

            assertEquals(
                    3,
                    attempts.get()
            );

            assertEquals(
                    deadLetterTopic,
                    recovered.topic()
            );

        } finally {

            container.stop();

            producerFactory.destroy();
        }
    }

    @Test
    void shouldRecoverAfterTransientFailure()
            throws Exception {

        String topic = "test.transient." + UUID.randomUUID();

        createTopics(topic, topic + ".DLT");

        var producerFactory =
                new DefaultKafkaProducerFactory<String, String>(
                        producerProperties()
                );

        var template =
                new KafkaTemplate<String, String>(
                        producerFactory
                );

        var consumerFactory =
                new DefaultKafkaConsumerFactory<String, String>(
                        consumerProperties(
                                "transient-test-" + UUID.randomUUID())
                );

        var properties = new ContainerProperties(topic);

        properties.setAckMode(
                ContainerProperties.AckMode.RECORD
        );

        var attempts = new AtomicInteger();

        var processed =
                new java.util.concurrent.CountDownLatch(1);

        properties.setMessageListener(
                (MessageListener<String, String>) record -> {

                    if (attempts.incrementAndGet() == 1) {

                        throw new IllegalStateException(
                                "Transient processing failure");
                    }

                    processed.countDown();
                }
        );

        var container =
                new KafkaMessageListenerContainer<>(
                        consumerFactory,
                        properties
                );

        container.setCommonErrorHandler(
                new KafkaConsumerConfiguration()
                        .kafkaErrorHandler(
                                template,
                                100L,
                                2L
                        )
        );

        try {

            container.start();

            template.send(
                    topic,
                    "transient-key",
                    "transient-payload"
            ).get(20, TimeUnit.SECONDS);

            org.junit.jupiter.api.Assertions.assertTrue(
                    processed.await(60, TimeUnit.SECONDS)
            );

            assertEquals(2, attempts.get());

        } finally {

            container.stop();

            producerFactory.destroy();
        }
    }

    private void createTopics(String... topics)
            throws Exception {

        try (
                var admin = AdminClient.create(
                        Map.of(
                                AdminClientConfig
                                        .BOOTSTRAP_SERVERS_CONFIG,
                                KAFKA.getBootstrapServers()
                        )
                )
        ) {

            var definitions =
                    java.util.Arrays.stream(topics)
                            .map(name ->
                                    new NewTopic(
                                            name,
                                            1,
                                            (short) 1))
                            .toList();

            admin.createTopics(definitions)
                    .all()
                    .get(30, TimeUnit.SECONDS);
        }
    }

    private Map<String, Object> producerProperties() {

        Map<String, Object> properties =
                new HashMap<>();

        properties.put(
                ProducerConfig.BOOTSTRAP_SERVERS_CONFIG,
                KAFKA.getBootstrapServers());

        properties.put(
                ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG,
                StringSerializer.class);

        properties.put(
                ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG,
                StringSerializer.class);

        properties.put(
                ProducerConfig.ACKS_CONFIG,
                "all");

        return properties;
    }

    private Map<String, Object> consumerProperties(
            String groupId) {

        Map<String, Object> properties =
                new HashMap<>();

        properties.put(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG,
                KAFKA.getBootstrapServers());

        properties.put(
                ConsumerConfig.GROUP_ID_CONFIG,
                groupId);

        properties.put(
                ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG,
                StringDeserializer.class);

        properties.put(
                ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG,
                StringDeserializer.class);

        properties.put(
                ConsumerConfig.AUTO_OFFSET_RESET_CONFIG,
                "earliest");

        properties.put(
                ConsumerConfig.ENABLE_AUTO_COMMIT_CONFIG,
                false);

        return properties;
    }
}
