package com.euroflow.order.domain;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class OrderProductDetailsTest {

    private final UUID tenantId = UUID.randomUUID();

    @Test
    void shouldCreateOrderWithProductDetails() {

        var order = new Order(
                tenantId, "REF-001", "SKU-001", 10);

        assertEquals("SKU-001", order.getSku());
        assertEquals(10, order.getQuantity());
        assertTrue(order.hasProductDetails());
        assertEquals(OrderStatus.CREATED, order.getStatus());
    }

    @Test
    void shouldPreserveLegacyOrderCompatibility() {

        var order = new Order(tenantId, "REF-001");

        assertFalse(order.hasProductDetails());
        assertNull(order.getSku());
        assertNull(order.getQuantity());
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1, -100})
    void shouldRejectInvalidQuantity(int quantity) {

        assertThrows(
                IllegalArgumentException.class,
                () -> new Order(
                        tenantId, "REF", "SKU", quantity)
        );
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "   "})
    void shouldRejectBlankSku(String sku) {

        assertThrows(
                IllegalArgumentException.class,
                () -> new Order(tenantId, "REF", sku, 1)
        );
    }

    @Test
    void shouldRejectNullSku() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new Order(tenantId, "REF", null, 1)
        );
    }

    @Test
    void shouldRejectOversizedSku() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new Order(
                        tenantId, "REF", "X".repeat(101), 1)
        );
    }

    @Test
    void shouldRehydrateProductDetails() {

        var original = new Order(
                tenantId, "REF", "SKU", 10);

        var restored = Order.rehydrate(
                original.getId(),
                original.getTenantId(),
                original.getCustomerReference(),
                original.getSku(),
                original.getQuantity(),
                original.getStatus(),
                original.getCreatedAt(),
                0L
        );

        assertEquals(original.getSku(), restored.getSku());
        assertEquals(original.getQuantity(), restored.getQuantity());
        assertEquals(original.getId(), restored.getId());
    }
}
