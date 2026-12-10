package com.euroflow.order.application;

import com.euroflow.events.EventEnvelope;

public interface OrderEventOutbox {

    void append(EventEnvelope<?> event);
}
