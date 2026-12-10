package com.euroflow.events;

import java.util.Objects;
import java.util.UUID;

public record ShipmentCreationFailedPayload(
        UUID orderId,
        UUID reservationId,
        String reason
) {

    public ShipmentCreationFailedPayload {

        Objects.requireNonNull(orderId, "Order ID is required");
        Objects.requireNonNull(reservationId, "Reservation ID is required");

        EventValidation.requireText(reason, "Reason", 500);
    }
}
