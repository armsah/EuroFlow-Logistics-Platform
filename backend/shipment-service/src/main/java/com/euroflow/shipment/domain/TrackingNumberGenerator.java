package com.euroflow.shipment.domain;

import java.util.Locale;
import java.util.UUID;

public final class TrackingNumberGenerator {

    private TrackingNumberGenerator() {
    }

    public static String generate() {

        return "EF-" + UUID.randomUUID()
                .toString()
                .replace("-", "")
                .toUpperCase(Locale.ROOT);
    }
}
