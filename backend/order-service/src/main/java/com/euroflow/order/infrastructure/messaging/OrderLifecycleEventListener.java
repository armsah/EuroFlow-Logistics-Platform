package com.euroflow.order.infrastructure.messaging;

import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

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
}
