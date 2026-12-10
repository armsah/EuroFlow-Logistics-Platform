package com.euroflow.inventory.infrastructure.messaging;

import com.euroflow.events.EventCodec;
import com.euroflow.events.EventEnvelope;
import com.euroflow.events.EventTopics;
import com.euroflow.events.EventType;
import com.euroflow.events.OrderCreatedPayload;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.ArgumentMatchers.anyString;

class KafkaEventPublisherTest {

    private KafkaTemplate<String, String> kafkaTemplate;
    private KafkaEventPublisher publisher;
    private EventEnvelope<OrderCreatedPayload> event;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {

        kafkaTemplate = mock(KafkaTemplate.class);
        publisher = new KafkaEventPublisher(kafkaTemplate);

        UUID tenantId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();

        event = EventEnvelope.create(
                EventType.ORDER_CREATED,
                tenantId,
                orderId,
                orderId,
                null,
                "inventory-service",
                new OrderCreatedPayload(
                        orderId, "REF-001", "SKU-001", 10)
        );
    }

    @Test
    void shouldPublishCorrectTopicKeyAndPayload() {

        CompletableFuture<SendResult<String, String>> future =
                CompletableFuture.completedFuture(null);

        when(kafkaTemplate.send(
                anyString(), anyString(), anyString()))
                .thenReturn(future);

        assertSame(future, publisher.publish(event));

        verify(kafkaTemplate).send(
                EventTopics.ORDER_CREATED,
                event.partitionKey(),
                new EventCodec().encode(event)
        );
    }

    @Test
    void shouldPropagateBrokerFailure() {

        CompletableFuture<SendResult<String, String>> future =
                CompletableFuture.failedFuture(
                        new IllegalStateException("Broker unavailable")
                );

        when(kafkaTemplate.send(
                anyString(), anyString(), anyString()))
                .thenReturn(future);

        assertTrue(
                publisher.publish(event).isCompletedExceptionally()
        );
    }

    @Test
    void shouldRejectInvalidEventBeforePublishing() {

        EventEnvelope<?> invalid = EventEnvelope.create(
                EventType.SHIPMENT_CREATED,
                event.tenantId(),
                event.aggregateId(),
                event.correlationId(),
                null,
                "inventory-service",
                event.payload()
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> publisher.publish(invalid)
        );

        verifyNoInteractions(kafkaTemplate);
    }
}
