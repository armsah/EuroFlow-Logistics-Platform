package com.euroflow.order.infrastructure.messaging;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import com.euroflow.events.ConsumerTracing;
import com.euroflow.events.EventCodec;
import com.euroflow.events.EventTopics;
import com.euroflow.order.application.OrderLifecycleService;
import com.euroflow.order.application.SagaPrerequisiteException;
import com.euroflow.order.infrastructure.deferred.DeferredSagaEventRepository;

@Component
@Profile("postgres")
@ConditionalOnProperty(
        prefix = "euroflow.messaging",
        name = "enabled",
        havingValue = "true"
)
public class OrderLifecycleEventListener {

    private final OrderLifecycleService service;
    private final DeferredSagaEventRepository deferred;
    private final EventCodec codec = new EventCodec();

    public OrderLifecycleEventListener(
            OrderLifecycleService service,
            DeferredSagaEventRepository deferred) {

        this.service = service;
        this.deferred = deferred;
    }

    @KafkaListener(
            topics = {
                    EventTopics.SHIPMENT_STATUS_CHANGED,
                    EventTopics.SHIPMENT_CREATION_FAILED,
                    EventTopics.INVENTORY_RELEASED
            },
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

            try {
                service.process(event);

            } catch (SagaPrerequisiteException exception) {
                deferred.defer(event);
            }
                }
        );
    }
}
