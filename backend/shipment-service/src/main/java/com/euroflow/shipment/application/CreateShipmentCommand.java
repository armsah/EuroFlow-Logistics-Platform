package com.euroflow.shipment.application;

import java.util.UUID;

public record CreateShipmentCommand(
        UUID tenantId,
        UUID orderId
) {
}
