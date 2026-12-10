package com.euroflow.inventory.domain;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class InventoryItemTest {

    private UUID tenantId;
    private InventoryItem item;

    @BeforeEach
    void setUp() {

        tenantId = UUID.randomUUID();

        item = new InventoryItem(
                tenantId,
                "SKU-001",
                100
        );
    }

    @Test
    void shouldCreateInventoryItem() {

        assertNotNull(item.getId());
        assertEquals(tenantId, item.getTenantId());
        assertEquals("SKU-001", item.getSku());
        assertEquals(100, item.getTotalQuantity());
        assertEquals(0, item.getReservedQuantity());
        assertEquals(100, item.getAvailableQuantity());
        assertNotNull(item.getCreatedAt());
        assertNull(item.getVersion());
    }

    @Test
    void shouldAllowZeroInitialStock() {

        InventoryItem emptyItem =
                new InventoryItem(tenantId, "SKU-002", 0);

        assertEquals(0, emptyItem.getAvailableQuantity());
    }

    @Test
    void shouldReserveStock() {

        item.reserve(30);

        assertEquals(100, item.getTotalQuantity());
        assertEquals(30, item.getReservedQuantity());
        assertEquals(70, item.getAvailableQuantity());
    }

    @Test
    void shouldReserveAllAvailableStock() {

        item.reserve(100);

        assertEquals(100, item.getReservedQuantity());
        assertEquals(0, item.getAvailableQuantity());
    }

    @Test
    void shouldRejectInsufficientStock() {

        assertThrows(
                InsufficientStockException.class,
                () -> item.reserve(101)
        );

        assertEquals(0, item.getReservedQuantity());
        assertEquals(100, item.getAvailableQuantity());
    }

    @Test
    void shouldReleaseReservedStock() {

        item.reserve(30);
        item.release(10);

        assertEquals(20, item.getReservedQuantity());
        assertEquals(80, item.getAvailableQuantity());
    }

    @Test
    void shouldRejectExcessiveRelease() {

        item.reserve(20);

        assertThrows(
                IllegalStateException.class,
                () -> item.release(21)
        );

        assertEquals(20, item.getReservedQuantity());
    }

    @Test
    void shouldReplenishStock() {

        item.reserve(20);
        item.replenish(50);

        assertEquals(150, item.getTotalQuantity());
        assertEquals(20, item.getReservedQuantity());
        assertEquals(130, item.getAvailableQuantity());
    }

    @Test
    void shouldConsumeReservedStock() {

        item.reserve(40);
        item.consumeReserved(25);

        assertEquals(75, item.getTotalQuantity());
        assertEquals(15, item.getReservedQuantity());
        assertEquals(60, item.getAvailableQuantity());
    }

    @Test
    void shouldRejectExcessiveConsumption() {

        item.reserve(10);

        assertThrows(
                IllegalStateException.class,
                () -> item.consumeReserved(11)
        );

        assertEquals(100, item.getTotalQuantity());
        assertEquals(10, item.getReservedQuantity());
    }

    @Test
    void shouldRejectMissingTenant() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new InventoryItem(null, "SKU-001", 100)
        );
    }

    @Test
    void shouldRejectNullSku() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new InventoryItem(tenantId, null, 100)
        );
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "   "})
    void shouldRejectBlankSku(String sku) {

        assertThrows(
                IllegalArgumentException.class,
                () -> new InventoryItem(tenantId, sku, 100)
        );
    }

    @Test
    void shouldRejectOversizedSku() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new InventoryItem(
                        tenantId,
                        "A".repeat(101),
                        100
                )
        );
    }

    @Test
    void shouldRejectNegativeInitialStock() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new InventoryItem(
                        tenantId,
                        "SKU-001",
                        -1
                )
        );
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1, -100})
    void shouldRejectInvalidReservationQuantity(int quantity) {

        assertThrows(
                IllegalArgumentException.class,
                () -> item.reserve(quantity)
        );
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1, -100})
    void shouldRejectInvalidReleaseQuantity(int quantity) {

        assertThrows(
                IllegalArgumentException.class,
                () -> item.release(quantity)
        );
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1, -100})
    void shouldRejectInvalidReplenishmentQuantity(int quantity) {

        assertThrows(
                IllegalArgumentException.class,
                () -> item.replenish(quantity)
        );
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1, -100})
    void shouldRejectInvalidConsumptionQuantity(int quantity) {

        assertThrows(
                IllegalArgumentException.class,
                () -> item.consumeReserved(quantity)
        );
    }

    @Test
    void shouldPreventIntegerOverflow() {

        InventoryItem maximumItem = new InventoryItem(
                tenantId,
                "SKU-MAX",
                Integer.MAX_VALUE
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> maximumItem.replenish(1)
        );

        assertEquals(
                Integer.MAX_VALUE,
                maximumItem.getTotalQuantity()
        );
    }

    @Test
    void shouldRehydrateInventoryItem() {

        UUID id = UUID.randomUUID();
        Instant createdAt = Instant.now();

        InventoryItem restored = InventoryItem.rehydrate(
                id,
                tenantId,
                "SKU-001",
                100,
                25,
                createdAt,
                3L
        );

        assertEquals(id, restored.getId());
        assertEquals(tenantId, restored.getTenantId());
        assertEquals(100, restored.getTotalQuantity());
        assertEquals(25, restored.getReservedQuantity());
        assertEquals(75, restored.getAvailableQuantity());
        assertEquals(createdAt, restored.getCreatedAt());
        assertEquals(3L, restored.getVersion());
    }

    @Test
    void shouldRejectInvalidRehydratedReservation() {

        assertThrows(
                IllegalArgumentException.class,
                () -> InventoryItem.rehydrate(
                        UUID.randomUUID(),
                        tenantId,
                        "SKU-001",
                        100,
                        101,
                        Instant.now(),
                        0L
                )
        );
    }

    @Test
    void shouldRejectNegativeVersion() {

        assertThrows(
                IllegalArgumentException.class,
                () -> InventoryItem.rehydrate(
                        UUID.randomUUID(),
                        tenantId,
                        "SKU-001",
                        100,
                        0,
                        Instant.now(),
                        -1L
                )
        );
    }

    @Test
    void shouldMaintainInventoryInvariantsThroughoutLifecycle() {

        item.reserve(40);
        item.release(10);
        item.replenish(20);
        item.consumeReserved(30);

        assertEquals(90, item.getTotalQuantity());
        assertEquals(0, item.getReservedQuantity());
        assertEquals(90, item.getAvailableQuantity());
    }
}
