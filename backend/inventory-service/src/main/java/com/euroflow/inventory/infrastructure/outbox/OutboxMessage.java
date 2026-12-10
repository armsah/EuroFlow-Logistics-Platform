package com.euroflow.inventory.infrastructure.outbox;

import java.util.UUID;

public record OutboxMessage(
        UUID eventId,
        String topic,
        String partitionKey,
        String payload,
        int attempts) {
}
