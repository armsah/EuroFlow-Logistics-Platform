package com.euroflow.inventory.infrastructure.messaging;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import com.euroflow.events.ConsumerTracing;
import com.euroflow.events.EventCodec;
import com.euroflow.events.EventTopics;
import com.euroflow.inventory.application.InventoryReservationService;

@Component
@ConditionalOnProperty(
        prefix = "euroflow.messaging",
        name = "enabled",
        havingValue = "true"
)
public class OrderCreatedEventListener {

    private final InventoryReservationService service;
    private final EventCodec codec = new EventCodec();

    public OrderCreatedEventListener(
            InventoryReservationService service) {

        this.service = service;
    }

    @KafkaListener(
            topics = EventTopics.ORDER_CREATED,
            groupId = "${spring.kafka.consumer.group-id}"
    )
    public void consume(
            ConsumerRecord<String, String> record) {

        Map<String, String> traceHeaders = new HashMap<>();

        for (String name : new String[]{"traceparent", "tracestate"}) {
            var header = record.headers().lastHeader(name);

            if (header != null && header.value() != null) {
                traceHeaders.put(
                        name,
                        new String(
                                header.value(),
                                StandardCharsets.UTF_8
                        )
                );
            }
        }

        ConsumerTracing.process(
                record.topic(),
                traceHeaders,
                () -> {
            var event = codec.decode(
                    record.topic(),
                    record.key(),
                    record.value()
            );

            service.processOrderCreated(event);
                }
        );
    }
}
