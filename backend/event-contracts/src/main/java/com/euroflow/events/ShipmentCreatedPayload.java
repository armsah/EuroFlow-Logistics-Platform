package com.euroflow.events;

import java.util.Objects;
import java.util.UUID;

public record ShipmentCreatedPayload(
        UUID orderId,
        UUID shipmentId,
        String trackingNumber
) {

    public ShipmentCreatedPayload {

        Objects.requireNonNull(orderId, "Order ID is required");
        Objects.requireNonNull(shipmentId, "Shipment ID is required");

        EventValidation.requireText(
                trackingNumber, "Tracking number", 100);
    }
}
