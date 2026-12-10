package com.euroflow.order.domain;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class OrderValidationTest {

    private final UUID tenantId = UUID.randomUUID();

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "   ", "\t", "\n"})
    void shouldRejectMissingOrBlankCustomerReference(String reference) {

        assertThrows(
                IllegalArgumentException.class,
                () -> new Order(tenantId, reference)
        );
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 2, 50, 99, 100})
    void shouldAcceptValidCustomerReferenceLengths(int length) {

        String reference = "A".repeat(length);

        Order order = new Order(tenantId, reference);

        assertEquals(reference, order.getCustomerReference());
        assertEquals(OrderStatus.CREATED, order.getStatus());
    }

    @ParameterizedTest
    @ValueSource(ints = {101, 102, 200, 1000})
    void shouldRejectExcessiveCustomerReferenceLengths(int length) {

        String reference = "A".repeat(length);

        assertThrows(
                IllegalArgumentException.class,
                () -> new Order(tenantId, reference)
        );
    }
}
