package com.euroflow.inventory.application;

import com.euroflow.events.EventEnvelope;

public interface InventoryEventOutbox {

    void append(EventEnvelope<?> event);
}
