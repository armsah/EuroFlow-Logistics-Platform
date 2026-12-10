package com.euroflow.events;

import java.util.UUID;

final class UUIDValidator {

    private UUIDValidator() {
    }

    static void validateAggregate(EventEnvelope<?> event) {

        UUID orderId = switch (event.payload()) {

            case OrderCreatedPayload payload ->
                    payload.orderId();

            case InventoryReservedPayload payload ->
                    payload.orderId();

            case InventoryRejectedPayload payload ->
                    payload.orderId();

            case InventoryReleaseRequestedPayload payload ->
                    payload.orderId();

            case InventoryReleasedPayload payload ->
                    payload.orderId();

            case ShipmentCreatedPayload payload ->
                    payload.orderId();

            case ShipmentStatusChangedPayload payload ->
                    payload.orderId();

            case ShipmentCreationFailedPayload payload ->
                    payload.orderId();

            default -> throw new IllegalArgumentException(
                    "Unsupported event payload"
            );
        };

        if (!event.aggregateId().equals(orderId)) {
            throw new IllegalArgumentException(
                    "Event aggregate ID must match order ID"
            );
        }
    }
}
