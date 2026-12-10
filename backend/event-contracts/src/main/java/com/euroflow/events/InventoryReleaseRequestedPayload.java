package com.euroflow.events;

import java.util.Objects;
import java.util.UUID;

public record InventoryReleaseRequestedPayload(
        UUID orderId,
        UUID reservationId,
        String reason
) {

    public InventoryReleaseRequestedPayload {

        Objects.requireNonNull(orderId, "Order ID is required");
        Objects.requireNonNull(reservationId, "Reservation ID is required");

        EventValidation.requireText(reason, "Reason", 500);
    }
}
