package com.euroflow.shipment.application;

import java.util.UUID;

public class DuplicateShipmentException extends RuntimeException {

    public DuplicateShipmentException(UUID orderId) {
        super("Shipment already exists for order: " + orderId);
    }
}
