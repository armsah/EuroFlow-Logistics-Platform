package com.euroflow.inventory.infrastructure.messaging;

import com.euroflow.events.EventCodec;
import com.euroflow.events.EventEnvelope;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.stereotype.Component;

import java.util.concurrent.CompletableFuture;

@Component
@ConditionalOnProperty(
        prefix = "euroflow.messaging",
        name = "enabled",
        havingValue = "true"
)
public class KafkaEventPublisher {

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final EventCodec codec = new EventCodec();

    public KafkaEventPublisher(
            KafkaTemplate<String, String> kafkaTemplate) {
        this.kafkaTemplate = kafkaTemplate;
    }

    public CompletableFuture<SendResult<String, String>> publish(
            EventEnvelope<?> event) {

        return kafkaTemplate.send(
                event.eventType().getTopic(),
                event.partitionKey(),
                codec.encode(event)
        );
    }
}
