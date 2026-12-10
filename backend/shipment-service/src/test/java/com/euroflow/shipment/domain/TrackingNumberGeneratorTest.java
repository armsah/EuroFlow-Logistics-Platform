package com.euroflow.shipment.domain;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TrackingNumberGeneratorTest {

    @Test
    void shouldGenerateTrackingNumber() {

        String trackingNumber =
                TrackingNumberGenerator.generate();

        assertNotNull(trackingNumber);

        assertFalse(trackingNumber.isBlank());
    }

    @Test
    void shouldUseEuroFlowPrefix() {

        assertTrue(
                TrackingNumberGenerator.generate()
                        .startsWith("EF-")
        );
    }

    @Test
    void shouldGenerateCorrectTrackingNumberLength() {

        assertEquals(
                35,
                TrackingNumberGenerator.generate().length()
        );
    }

    @Test
    void shouldGenerateValidTrackingNumberFormat() {

        assertTrue(
                TrackingNumberGenerator.generate()
                        .matches("^EF-[A-F0-9]{32}$")
        );
    }

    @Test
    void shouldGenerateDifferentTrackingNumbers() {

        assertNotEquals(
                TrackingNumberGenerator.generate(),
                TrackingNumberGenerator.generate()
        );
    }

    @Test
    void shouldGenerateTenThousandDistinctTrackingNumbers() {

        Set<String> trackingNumbers = new HashSet<>();

        for (int i = 0; i < 10_000; i++) {

            assertTrue(
                    trackingNumbers.add(
                            TrackingNumberGenerator.generate()
                    )
            );
        }

        assertEquals(
                10_000,
                trackingNumbers.size()
        );
    }
}
