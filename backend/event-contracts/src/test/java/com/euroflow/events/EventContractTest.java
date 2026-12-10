package com.euroflow.events;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Instant;
import java.util.HashSet;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class EventContractTest {

    private final UUID tenantId = UUID.randomUUID();
    private final UUID orderId = UUID.randomUUID();
    private final UUID reservationId = UUID.randomUUID();
    private final UUID shipmentId = UUID.randomUUID();
    private final UUID inventoryItemId = UUID.randomUUID();

    private final EventCodec codec = new EventCodec();

    private Object payload(EventType type) {

        return switch (type) {

            case ORDER_CREATED ->
                    new OrderCreatedPayload(
                            orderId, "REF-001", "SKU-001", 10);

            case INVENTORY_RESERVED ->
                    new InventoryReservedPayload(
                            orderId, inventoryItemId,
                            reservationId, "SKU-001", 10);

            case INVENTORY_REJECTED ->
                    new InventoryRejectedPayload(
                            orderId, "SKU-001", 10,
                            "Insufficient stock");

            case INVENTORY_RELEASE_REQUESTED ->
                    new InventoryReleaseRequestedPayload(
                            orderId, reservationId,
                            "Shipment creation failed");

            case INVENTORY_RELEASED ->
                    new InventoryReleasedPayload(
                            orderId, reservationId,
                            "SKU-001", 10);

            case SHIPMENT_CREATED ->
                    new ShipmentCreatedPayload(
                            orderId, shipmentId, "EF-001");

            case SHIPMENT_STATUS_CHANGED ->
                    new ShipmentStatusChangedPayload(
                            orderId, shipmentId,
                            ShipmentEventStatus.CREATED,
                            ShipmentEventStatus.READY_FOR_DISPATCH,
                            1);

            case SHIPMENT_CREATION_FAILED ->
                    new ShipmentCreationFailedPayload(
                            orderId, reservationId,
                            "Shipment creation failed");
        };
    }

    private EventEnvelope<?> event(EventType type) {

        return EventEnvelope.create(
                type,
                tenantId,
                orderId,
                orderId,
                null,
                "test-service",
                payload(type)
        );
    }

    @ParameterizedTest
    @EnumSource(EventType.class)
    void shouldValidateEveryEventContract(EventType type) {

        assertDoesNotThrow(
                () -> EventContractRegistry.validate(event(type))
        );
    }

    @ParameterizedTest
    @EnumSource(EventType.class)
    void shouldSerializeAndDeserializeEveryEvent(EventType type) {

        EventEnvelope<?> original = event(type);

        EventEnvelope<?> decoded =
                codec.decode(codec.encode(original));

        assertEquals(original, decoded);
    }

    @ParameterizedTest
    @EnumSource(EventType.class)
    void shouldValidateTopicAndPartitionKey(EventType type) {

        EventEnvelope<?> original = event(type);

        EventEnvelope<?> decoded = codec.decode(
                type.getTopic(),
                original.partitionKey(),
                codec.encode(original)
        );

        assertEquals(original, decoded);
    }

    @ParameterizedTest
    @EnumSource(EventType.class)
    void shouldResolveCorrectPayloadType(EventType type) {

        assertEquals(
                payload(type).getClass(),
                EventContractRegistry.payloadType(type)
        );
    }

    @Test
    void shouldHaveEightUniqueTopics() {

        assertEquals(8, EventTopics.all().size());

        assertEquals(
                8,
                new HashSet<>(EventTopics.all()).size()
        );
    }

    @Test
    void shouldGenerateTenantScopedPartitionKey() {

        assertEquals(
                tenantId + ":" + orderId,
                event(EventType.ORDER_CREATED).partitionKey()
        );
    }

    @Test
    void shouldGenerateUniqueEventIds() {

        assertNotEquals(
                event(EventType.ORDER_CREATED).eventId(),
                event(EventType.ORDER_CREATED).eventId()
        );
    }

    @Test
    void shouldRejectIncorrectPayloadType() {

        EventEnvelope<?> invalid = EventEnvelope.create(
                EventType.ORDER_CREATED,
                tenantId,
                orderId,
                orderId,
                null,
                "test-service",
                payload(EventType.SHIPMENT_CREATED)
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> codec.encode(invalid)
        );
    }

    @Test
    void shouldRejectIncorrectAggregateId() {

        EventEnvelope<?> invalid = EventEnvelope.create(
                EventType.ORDER_CREATED,
                tenantId,
                UUID.randomUUID(),
                orderId,
                null,
                "test-service",
                payload(EventType.ORDER_CREATED)
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> codec.encode(invalid)
        );
    }

    @Test
    void shouldRejectIncorrectTopic() {

        EventEnvelope<?> original =
                event(EventType.ORDER_CREATED);

        assertThrows(
                IllegalArgumentException.class,
                () -> codec.decode(
                        EventTopics.SHIPMENT_CREATED,
                        original.partitionKey(),
                        codec.encode(original))
        );
    }

    @Test
    void shouldRejectIncorrectPartitionKey() {

        EventEnvelope<?> original =
                event(EventType.ORDER_CREATED);

        assertThrows(
                IllegalArgumentException.class,
                () -> codec.decode(
                        EventTopics.ORDER_CREATED,
                        "incorrect-key",
                        codec.encode(original))
        );
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{}",
            "[]",
            "null",
            "{\"eventType\":\"UNKNOWN\"}"
    })
    void shouldRejectInvalidEventJson(String json) {

        assertThrows(
                RuntimeException.class,
                () -> codec.decode(json)
        );
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1, -100})
    void shouldRejectInvalidOrderQuantity(int quantity) {

        assertThrows(
                IllegalArgumentException.class,
                () -> new OrderCreatedPayload(
                        orderId, "REF-001", "SKU-001", quantity)
        );
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "   "})
    void shouldRejectBlankSku(String sku) {

        assertThrows(
                IllegalArgumentException.class,
                () -> new OrderCreatedPayload(
                        orderId, "REF-001", sku, 10)
        );
    }

    @Test
    void shouldRejectOversizedSku() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new OrderCreatedPayload(
                        orderId, "REF-001", "A".repeat(101), 10)
        );
    }

    @Test
    void shouldRejectUnsupportedEventVersion() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new EventEnvelope<>(
                        UUID.randomUUID(),
                        EventType.ORDER_CREATED,
                        2,
                        tenantId,
                        orderId,
                        orderId,
                        null,
                        Instant.now(),
                        "order-service",
                        payload(EventType.ORDER_CREATED))
        );
    }

    @Test
    void shouldRejectMissingTenant() {

        assertThrows(
                NullPointerException.class,
                () -> EventEnvelope.create(
                        EventType.ORDER_CREATED,
                        null,
                        orderId,
                        orderId,
                        null,
                        "order-service",
                        payload(EventType.ORDER_CREATED))
        );
    }

    @Test
    void shouldRejectBlankSource() {

        assertThrows(
                IllegalArgumentException.class,
                () -> EventEnvelope.create(
                        EventType.ORDER_CREATED,
                        tenantId,
                        orderId,
                        orderId,
                        null,
                        "",
                        payload(EventType.ORDER_CREATED))
        );
    }

    @Test
    void shouldRejectUnchangedShipmentStatus() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new ShipmentStatusChangedPayload(
                        orderId,
                        shipmentId,
                        ShipmentEventStatus.CREATED,
                        ShipmentEventStatus.CREATED,
                        1)
        );
    }

    @Test
    void shouldRejectInvalidShipmentVersion() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new ShipmentStatusChangedPayload(
                        orderId,
                        shipmentId,
                        ShipmentEventStatus.CREATED,
                        ShipmentEventStatus.READY_FOR_DISPATCH,
                        0)
        );
    }
}
