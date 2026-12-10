package com.euroflow.events;

import java.util.Objects;

public final class EventContractRegistry {

    private EventContractRegistry() {
    }

    public static Class<?> payloadType(EventType eventType) {

        Objects.requireNonNull(eventType);

        return switch (eventType) {

            case ORDER_CREATED ->
                    OrderCreatedPayload.class;

            case INVENTORY_RESERVED ->
                    InventoryReservedPayload.class;

            case INVENTORY_REJECTED ->
                    InventoryRejectedPayload.class;

            case INVENTORY_RELEASE_REQUESTED ->
                    InventoryReleaseRequestedPayload.class;

            case INVENTORY_RELEASED ->
                    InventoryReleasedPayload.class;

            case SHIPMENT_CREATED ->
                    ShipmentCreatedPayload.class;

            case SHIPMENT_STATUS_CHANGED ->
                    ShipmentStatusChangedPayload.class;

            case SHIPMENT_CREATION_FAILED ->
                    ShipmentCreationFailedPayload.class;
        };
    }

    public static void validate(EventEnvelope<?> event) {

        Objects.requireNonNull(event);

        Class<?> expectedType = payloadType(event.eventType());

        if (!expectedType.isInstance(event.payload())) {
            throw new IllegalArgumentException(
                    "Payload does not match event type: "
                            + event.eventType()
            );
        }

        UUIDValidator.validateAggregate(event);
    }
}
