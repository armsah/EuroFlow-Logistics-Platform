package com.euroflow.events;

import java.util.Objects;
import java.util.UUID;

public record ShipmentStatusChangedPayload(
        UUID orderId,
        UUID shipmentId,
        ShipmentEventStatus previousStatus,
        ShipmentEventStatus currentStatus,
        long shipmentVersion
) {

    public ShipmentStatusChangedPayload {

        Objects.requireNonNull(orderId, "Order ID is required");
        Objects.requireNonNull(shipmentId, "Shipment ID is required");
        Objects.requireNonNull(previousStatus, "Previous status is required");
        Objects.requireNonNull(currentStatus, "Current status is required");

        if (previousStatus == currentStatus) {
            throw new IllegalArgumentException(
                    "Shipment status must change"
            );
        }

        if (shipmentVersion < 1) {
            throw new IllegalArgumentException(
                    "Shipment version must be positive"
            );
        }
    }
}
