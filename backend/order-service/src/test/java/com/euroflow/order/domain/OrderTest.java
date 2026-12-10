package com.euroflow.order.domain;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import org.junit.jupiter.api.Test;

class OrderTest {

    private final UUID tenantId = UUID.randomUUID();

    @Test
    void shouldCreateOrderWithInitialStatus() {
        Order order = new Order(tenantId, "REF-001");

        assertNotNull(order.getId());
        assertNotNull(order.getCreatedAt());
        assertEquals(tenantId, order.getTenantId());
        assertEquals("REF-001", order.getCustomerReference());
        assertEquals(OrderStatus.CREATED, order.getStatus());
    }

    @Test
    void shouldRejectMissingTenantId() {
        assertThrows(IllegalArgumentException.class,
            () -> new Order(null, "REF-001"));
    }

    @Test
    void shouldRejectBlankCustomerReference() {
        assertThrows(IllegalArgumentException.class,
            () -> new Order(tenantId, " "));
    }

    @Test
    void shouldCompleteOrderLifecycle() {
        Order order = new Order(tenantId, "REF-001");

        order.reserveInventory();
        assertEquals(OrderStatus.INVENTORY_RESERVED, order.getStatus());

        order.createShipment();
        assertEquals(OrderStatus.SHIPMENT_CREATED, order.getStatus());

        order.ship();
        assertEquals(OrderStatus.SHIPPED, order.getStatus());

        order.deliver();
        assertEquals(OrderStatus.DELIVERED, order.getStatus());
    }

    @Test
    void shouldRejectInventory() {
        Order order = new Order(tenantId, "REF-001");

        order.rejectInventory();

        assertEquals(OrderStatus.INVENTORY_REJECTED, order.getStatus());
    }

    @Test
    void shouldCancelCreatedOrder() {
        Order order = new Order(tenantId, "REF-001");

        order.cancel();

        assertEquals(OrderStatus.CANCELLED, order.getStatus());
    }

    @Test
    void shouldRejectInvalidTransition() {
        Order order = new Order(tenantId, "REF-001");

        assertThrows(IllegalStateException.class, order::deliver);
        assertEquals(OrderStatus.CREATED, order.getStatus());
    }

    @Test
    void shouldAllowCancellationAfterInventoryReservation() {

        Order order = new Order(
            UUID.randomUUID(),
            "REF-001"
        );

        order.reserveInventory();

        order.cancel();

        assertEquals(
            OrderStatus.CANCELLED,
            order.getStatus()
        );
    }

    @Test
    void shouldAllowCancellationAfterShipmentCreation() {

        Order order = new Order(
            UUID.randomUUID(),
            "REF-001"
        );

        order.reserveInventory();
        order.createShipment();
        order.cancel();

        assertEquals(
            OrderStatus.CANCELLED,
            order.getStatus()
        );
    }

    @Test
    void shouldPreventCancellationAfterDispatch() {

        Order order = new Order(
            UUID.randomUUID(),
            "REF-001"
        );

        order.reserveInventory();
        order.createShipment();
        order.ship();

        assertThrows(
            IllegalStateException.class,
            order::cancel
        );

        assertEquals(
            OrderStatus.SHIPPED,
            order.getStatus()
        );
    }

    @Test
    void shouldPreventCancellationAfterDelivery() {

        Order order = new Order(
            UUID.randomUUID(),
            "REF-001"
        );

        order.reserveInventory();
        order.createShipment();
        order.ship();
        order.deliver();

        assertThrows(
            IllegalStateException.class,
            order::cancel
        );

        assertEquals(
            OrderStatus.DELIVERED,
            order.getStatus()
        );
    }

    @Test
    void shouldPreventCancellationAfterInventoryRejection() {

        Order order = new Order(
            UUID.randomUUID(),
            "REF-001"
        );

        order.rejectInventory();

        assertThrows(
            IllegalStateException.class,
            order::cancel
        );

        assertEquals(
            OrderStatus.INVENTORY_REJECTED,
            order.getStatus()
        );
    }

}
