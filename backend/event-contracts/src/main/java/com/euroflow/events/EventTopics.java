package com.euroflow.events;

import java.util.List;

public final class EventTopics {

    public static final String ORDER_CREATED =
            "euroflow.order.created.v1";

    public static final String INVENTORY_RESERVED =
            "euroflow.inventory.reserved.v1";

    public static final String INVENTORY_REJECTED =
            "euroflow.inventory.rejected.v1";

    public static final String INVENTORY_RELEASE_REQUESTED =
            "euroflow.inventory.release-requested.v1";

    public static final String INVENTORY_RELEASED =
            "euroflow.inventory.released.v1";

    public static final String SHIPMENT_CREATED =
            "euroflow.shipment.created.v1";

    public static final String SHIPMENT_STATUS_CHANGED =
            "euroflow.shipment.status-changed.v1";

    public static final String SHIPMENT_CREATION_FAILED =
            "euroflow.shipment.creation-failed.v1";

    public static final String DEAD_LETTER_SUFFIX = ".DLT";

    public static List<String> all() {
        return List.of(
                ORDER_CREATED,
                INVENTORY_RESERVED,
                INVENTORY_REJECTED,
                INVENTORY_RELEASE_REQUESTED,
                INVENTORY_RELEASED,
                SHIPMENT_CREATED,
                SHIPMENT_STATUS_CHANGED,
                SHIPMENT_CREATION_FAILED
        );
    }

    private EventTopics() {
    }
}
