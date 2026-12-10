package com.euroflow.shipment.api.dto;

import com.euroflow.shipment.application.ShipmentAction;

import jakarta.validation.constraints.NotNull;

public record ShipmentActionRequest(

        @NotNull(message = "Shipment action is required")
        ShipmentAction action

) {
}
