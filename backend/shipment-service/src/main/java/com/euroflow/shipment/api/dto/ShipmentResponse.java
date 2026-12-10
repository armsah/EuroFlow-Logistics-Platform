package com.euroflow.shipment.api.dto;

import com.euroflow.shipment.domain.Shipment;
import com.euroflow.shipment.domain.ShipmentStatus;

import java.time.Instant;
import java.util.UUID;

public record ShipmentResponse(

        UUID id,

        UUID orderId,

        String trackingNumber,

        ShipmentStatus status,

        Instant createdAt,

        Long version

) {

    public static ShipmentResponse from(Shipment shipment) {

        return new ShipmentResponse(
                shipment.getId(),
                shipment.getOrderId(),
                shipment.getTrackingNumber(),
                shipment.getStatus(),
                shipment.getCreatedAt(),
                shipment.getVersion()
        );
    }
}
