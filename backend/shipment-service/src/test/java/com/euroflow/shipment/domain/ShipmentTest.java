package com.euroflow.shipment.domain;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ShipmentTest {

    private UUID tenantId;

    private UUID orderId;

    private Shipment shipment;

    @BeforeEach
    void setUp() {

        tenantId = UUID.randomUUID();

        orderId = UUID.randomUUID();

        shipment = new Shipment(
                tenantId,
                orderId,
                "EF-TEST-001"
        );
    }

    @Test
    void shouldCreateShipment() {

        assertNotNull(shipment.getId());

        assertEquals(
                tenantId,
                shipment.getTenantId()
        );

        assertEquals(
                orderId,
                shipment.getOrderId()
        );

        assertEquals(
                "EF-TEST-001",
                shipment.getTrackingNumber()
        );

        assertEquals(
                ShipmentStatus.CREATED,
                shipment.getStatus()
        );

        assertNotNull(shipment.getCreatedAt());

        assertNull(shipment.getVersion());
    }

    @Test
    void shouldGenerateUniqueShipmentIds() {

        Shipment another = new Shipment(
                tenantId,
                orderId,
                "EF-TEST-002"
        );

        assertNotEquals(
                shipment.getId(),
                another.getId()
        );
    }

    @Test
    void shouldRejectMissingTenantId() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new Shipment(
                        null,
                        orderId,
                        "EF-TEST-001"
                )
        );
    }

    @Test
    void shouldRejectMissingOrderId() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new Shipment(
                        tenantId,
                        null,
                        "EF-TEST-001"
                )
        );
    }

    @Test
    void shouldRejectNullTrackingNumber() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new Shipment(
                        tenantId,
                        orderId,
                        null
                )
        );
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "   "})
    void shouldRejectBlankTrackingNumber(
            String trackingNumber) {

        assertThrows(
                IllegalArgumentException.class,
                () -> new Shipment(
                        tenantId,
                        orderId,
                        trackingNumber
                )
        );
    }

    @Test
    void shouldRejectOversizedTrackingNumber() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new Shipment(
                        tenantId,
                        orderId,
                        "A".repeat(101)
                )
        );
    }

    @Test
    void shouldAcceptMaximumTrackingNumberLength() {

        Shipment result = new Shipment(
                tenantId,
                orderId,
                "A".repeat(100)
        );

        assertEquals(
                100,
                result.getTrackingNumber().length()
        );
    }

    @Test
    void shouldPrepareShipmentForDispatch() {

        shipment.prepareForDispatch();

        assertEquals(
                ShipmentStatus.READY_FOR_DISPATCH,
                shipment.getStatus()
        );
    }

    @Test
    void shouldDispatchPreparedShipment() {

        shipment.prepareForDispatch();

        shipment.dispatch();

        assertEquals(
                ShipmentStatus.IN_TRANSIT,
                shipment.getStatus()
        );
    }

    @Test
    void shouldMarkShipmentOutForDelivery() {

        moveToOutForDelivery();

        assertEquals(
                ShipmentStatus.OUT_FOR_DELIVERY,
                shipment.getStatus()
        );
    }

    @Test
    void shouldDeliverShipment() {

        moveToOutForDelivery();

        shipment.deliver();

        assertEquals(
                ShipmentStatus.DELIVERED,
                shipment.getStatus()
        );
    }

    @Test
    void shouldMarkDeliveryAsFailed() {

        moveToOutForDelivery();

        shipment.failDelivery();

        assertEquals(
                ShipmentStatus.DELIVERY_FAILED,
                shipment.getStatus()
        );
    }

    @Test
    void shouldRetryFailedDelivery() {

        moveToOutForDelivery();

        shipment.failDelivery();

        shipment.retryDelivery();

        assertEquals(
                ShipmentStatus.OUT_FOR_DELIVERY,
                shipment.getStatus()
        );
    }

    @Test
    void shouldDeliverAfterRetry() {

        moveToOutForDelivery();

        shipment.failDelivery();

        shipment.retryDelivery();

        shipment.deliver();

        assertEquals(
                ShipmentStatus.DELIVERED,
                shipment.getStatus()
        );
    }

    @Test
    void shouldCancelCreatedShipment() {

        shipment.cancel();

        assertEquals(
                ShipmentStatus.CANCELLED,
                shipment.getStatus()
        );
    }

    @Test
    void shouldCancelPreparedShipment() {

        shipment.prepareForDispatch();

        shipment.cancel();

        assertEquals(
                ShipmentStatus.CANCELLED,
                shipment.getStatus()
        );
    }

    @Test
    void shouldRejectDispatchBeforePreparation() {

        assertThrows(
                IllegalStateException.class,
                shipment::dispatch
        );

        assertEquals(
                ShipmentStatus.CREATED,
                shipment.getStatus()
        );
    }

    @Test
    void shouldRejectDeliveryBeforeDispatch() {

        assertThrows(
                IllegalStateException.class,
                shipment::deliver
        );
    }

    @Test
    void shouldRejectRetryBeforeDeliveryFailure() {

        assertThrows(
                IllegalStateException.class,
                shipment::retryDelivery
        );
    }

    @Test
    void shouldRejectFailureBeforeDeliveryAttempt() {

        assertThrows(
                IllegalStateException.class,
                shipment::failDelivery
        );
    }

    @Test
    void shouldRejectOutForDeliveryBeforeDispatch() {

        assertThrows(
                IllegalStateException.class,
                shipment::markOutForDelivery
        );
    }

    @Test
    void shouldRejectRepeatedPreparation() {

        shipment.prepareForDispatch();

        assertThrows(
                IllegalStateException.class,
                shipment::prepareForDispatch
        );
    }

    @Test
    void shouldRejectRepeatedDispatch() {

        shipment.prepareForDispatch();

        shipment.dispatch();

        assertThrows(
                IllegalStateException.class,
                shipment::dispatch
        );
    }

    @ParameterizedTest
    @EnumSource(
            value = ShipmentStatus.class,
            names = {
                    "IN_TRANSIT",
                    "OUT_FOR_DELIVERY",
                    "DELIVERED",
                    "DELIVERY_FAILED",
                    "CANCELLED"
            }
    )
    void shouldRejectCancellationFromInvalidStatus(
            ShipmentStatus status) {

        Shipment existing = Shipment.rehydrate(
                UUID.randomUUID(),
                tenantId,
                orderId,
                "EF-TEST-001",
                status,
                Instant.now(),
                1L
        );

        assertThrows(
                IllegalStateException.class,
                existing::cancel
        );

        assertEquals(
                status,
                existing.getStatus()
        );
    }

    @ParameterizedTest
    @EnumSource(
            value = ShipmentStatus.class,
            names = {"DELIVERED", "CANCELLED"}
    )
    void shouldRejectTransitionsFromTerminalStatus(
            ShipmentStatus status) {

        Shipment terminal = Shipment.rehydrate(
                UUID.randomUUID(),
                tenantId,
                orderId,
                "EF-TEST-001",
                status,
                Instant.now(),
                1L
        );

        assertAll(

                () -> assertThrows(
                        IllegalStateException.class,
                        terminal::prepareForDispatch
                ),

                () -> assertThrows(
                        IllegalStateException.class,
                        terminal::dispatch
                ),

                () -> assertThrows(
                        IllegalStateException.class,
                        terminal::markOutForDelivery
                ),

                () -> assertThrows(
                        IllegalStateException.class,
                        terminal::deliver
                ),

                () -> assertThrows(
                        IllegalStateException.class,
                        terminal::failDelivery
                ),

                () -> assertThrows(
                        IllegalStateException.class,
                        terminal::retryDelivery
                ),

                () -> assertThrows(
                        IllegalStateException.class,
                        terminal::cancel
                )
        );

        assertEquals(
                status,
                terminal.getStatus()
        );
    }

    @ParameterizedTest
    @EnumSource(ShipmentStatus.class)
    void shouldRehydrateEveryShipmentStatus(
            ShipmentStatus status) {

        UUID id = UUID.randomUUID();

        Instant createdAt = Instant.now();

        Shipment restored = Shipment.rehydrate(
                id,
                tenantId,
                orderId,
                "EF-TEST-001",
                status,
                createdAt,
                5L
        );

        assertEquals(id, restored.getId());

        assertEquals(tenantId, restored.getTenantId());

        assertEquals(orderId, restored.getOrderId());

        assertEquals(status, restored.getStatus());

        assertEquals(createdAt, restored.getCreatedAt());

        assertEquals(5L, restored.getVersion());
    }

    @Test
    void shouldRejectNegativeVersion() {

        assertThrows(
                IllegalArgumentException.class,
                () -> Shipment.rehydrate(
                        UUID.randomUUID(),
                        tenantId,
                        orderId,
                        "EF-TEST-001",
                        ShipmentStatus.CREATED,
                        Instant.now(),
                        -1L
                )
        );
    }

    @Test
    void shouldRejectNullPersistedVersion() {

        assertThrows(
                NullPointerException.class,
                () -> Shipment.rehydrate(
                        UUID.randomUUID(),
                        tenantId,
                        orderId,
                        "EF-TEST-001",
                        ShipmentStatus.CREATED,
                        Instant.now(),
                        null
                )
        );
    }

    @Test
    void shouldRejectNullPersistedId() {

        assertThrows(
                NullPointerException.class,
                () -> Shipment.rehydrate(
                        null,
                        tenantId,
                        orderId,
                        "EF-TEST-001",
                        ShipmentStatus.CREATED,
                        Instant.now(),
                        0L
                )
        );
    }

    @Test
    void shouldRejectNullPersistedStatus() {

        assertThrows(
                NullPointerException.class,
                () -> Shipment.rehydrate(
                        UUID.randomUUID(),
                        tenantId,
                        orderId,
                        "EF-TEST-001",
                        null,
                        Instant.now(),
                        0L
                )
        );
    }

    @Test
    void shouldRejectNullCreationTimestamp() {

        assertThrows(
                NullPointerException.class,
                () -> Shipment.rehydrate(
                        UUID.randomUUID(),
                        tenantId,
                        orderId,
                        "EF-TEST-001",
                        ShipmentStatus.CREATED,
                        null,
                        0L
                )
        );
    }

    @Test
    void shouldPreserveIdentityThroughoutLifecycle() {

        UUID originalId = shipment.getId();

        Instant originalCreatedAt =
                shipment.getCreatedAt();

        moveToOutForDelivery();

        shipment.deliver();

        assertEquals(
                originalId,
                shipment.getId()
        );

        assertEquals(
                originalCreatedAt,
                shipment.getCreatedAt()
        );

        assertEquals(
                tenantId,
                shipment.getTenantId()
        );

        assertEquals(
                orderId,
                shipment.getOrderId()
        );

        assertEquals(
                "EF-TEST-001",
                shipment.getTrackingNumber()
        );
    }

    private void moveToOutForDelivery() {

        shipment.prepareForDispatch();

        shipment.dispatch();

        shipment.markOutForDelivery();
    }
}
