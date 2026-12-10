package com.euroflow.events;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public record EventEnvelope<T>(
        UUID eventId,
        EventType eventType,
        int eventVersion,
        UUID tenantId,
        UUID aggregateId,
        UUID correlationId,
        UUID causationId,
        Instant occurredAt,
        String source,
        T payload
) {

    public static final int CURRENT_VERSION = 1;

    public EventEnvelope {

        Objects.requireNonNull(eventId, "Event ID is required");
        Objects.requireNonNull(eventType, "Event type is required");
        Objects.requireNonNull(tenantId, "Tenant ID is required");
        Objects.requireNonNull(aggregateId, "Aggregate ID is required");
        Objects.requireNonNull(correlationId, "Correlation ID is required");
        Objects.requireNonNull(occurredAt, "Timestamp is required");
        Objects.requireNonNull(payload, "Payload is required");

        if (eventVersion != CURRENT_VERSION) {
            throw new IllegalArgumentException(
                    "Unsupported event version: " + eventVersion
            );
        }

        if (source == null || source.isBlank()) {
            throw new IllegalArgumentException(
                    "Event source is required"
            );
        }
    }

    public static <T> EventEnvelope<T> create(
            EventType eventType,
            UUID tenantId,
            UUID aggregateId,
            UUID correlationId,
            UUID causationId,
            String source,
            T payload
    ) {

        return new EventEnvelope<>(
                UUID.randomUUID(),
                eventType,
                CURRENT_VERSION,
                tenantId,
                aggregateId,
                correlationId,
                causationId,
                Instant.now(),
                source,
                payload
        );
    }

    public String partitionKey() {
        return tenantId + ":" + aggregateId;
    }
}
