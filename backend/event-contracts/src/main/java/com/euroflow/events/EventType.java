package com.euroflow.events;

public enum EventType {

    ORDER_CREATED(EventTopics.ORDER_CREATED),

    INVENTORY_RESERVED(EventTopics.INVENTORY_RESERVED),

    INVENTORY_REJECTED(EventTopics.INVENTORY_REJECTED),

    INVENTORY_RELEASE_REQUESTED(
            EventTopics.INVENTORY_RELEASE_REQUESTED),

    INVENTORY_RELEASED(EventTopics.INVENTORY_RELEASED),

    SHIPMENT_CREATED(EventTopics.SHIPMENT_CREATED),

    SHIPMENT_STATUS_CHANGED(
            EventTopics.SHIPMENT_STATUS_CHANGED),

    SHIPMENT_CREATION_FAILED(
            EventTopics.SHIPMENT_CREATION_FAILED);

    private final String topic;

    EventType(String topic) {
        this.topic = topic;
    }

    public String getTopic() {
        return topic;
    }
}
