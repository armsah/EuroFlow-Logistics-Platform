package com.euroflow.shipment.infrastructure.messaging;

import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import com.euroflow.events.EventCodec;
import com.euroflow.events.EventTopics;
import com.euroflow.shipment.application.ShipmentEventService;

@Component
@ConditionalOnProperty(
        prefix = "euroflow.messaging",
        name = "enabled",
        havingValue = "true"
)
public class InventoryReservedEventListener {

    private final ShipmentEventService service;
    private final EventCodec codec = new EventCodec();

    public InventoryReservedEventListener(
            ShipmentEventService service) {

        this.service = service;
    }

    @KafkaListener(
            topics = EventTopics.INVENTORY_RESERVED,
            groupId = "${spring.kafka.consumer.group-id}"
    )
    public void consume(
            ConsumerRecord<String, String> record) {

        service.processInventoryReserved(
                codec.decode(
                        record.topic(),
                        record.key(),
                        record.value()
                )
        );
    }
}