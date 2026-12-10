package com.euroflow.shipment.application;

import com.euroflow.events.EventEnvelope;

public interface ShipmentEventOutbox {

    void append(EventEnvelope<?> event);
}
