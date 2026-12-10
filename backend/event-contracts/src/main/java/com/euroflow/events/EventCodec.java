package com.euroflow.events;

import tools.jackson.databind.JavaType;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

public final class EventCodec {

    private final JsonMapper mapper;

    public EventCodec() {

        this.mapper = JsonMapper.builder()
                .findAndAddModules()
                .build();
    }

    public String encode(EventEnvelope<?> event) {

        EventContractRegistry.validate(event);

        return mapper.writeValueAsString(event);
    }

    public EventEnvelope<?> decode(String json) {

        JsonNode root = mapper.readTree(json);

        if (root == null || !root.isObject()) {
            throw new IllegalArgumentException(
                    "Event must be a JSON object"
            );
        }

        JsonNode eventTypeNode = root.get("eventType");

        if (eventTypeNode == null || !eventTypeNode.isString()) {
            throw new IllegalArgumentException(
                    "Event type is required"
            );
        }

        EventType eventType = EventType.valueOf(
                eventTypeNode.asString()
        );

        JavaType envelopeType = mapper.getTypeFactory()
                .constructParametricType(
                        EventEnvelope.class,
                        EventContractRegistry.payloadType(eventType)
                );

        EventEnvelope<?> event = mapper.readValue(
                json,
                envelopeType
        );

        EventContractRegistry.validate(event);

        return event;
    }

    public EventEnvelope<?> decode(
            String topic,
            String key,
            String json) {

        EventEnvelope<?> event = decode(json);

        if (!event.eventType().getTopic().equals(topic)) {
            throw new IllegalArgumentException(
                    "Event type does not match Kafka topic"
            );
        }

        if (!event.partitionKey().equals(key)) {
            throw new IllegalArgumentException(
                    "Event partition key does not match event identity"
            );
        }

        return event;
    }
}
