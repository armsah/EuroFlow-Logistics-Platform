package com.euroflow.order.application;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.euroflow.events.EventEnvelope;
import com.euroflow.events.EventType;
import com.euroflow.events.OrderCreatedPayload;
import com.euroflow.order.domain.Order;
import com.euroflow.order.domain.OrderRepository;

class OrderOutboxServiceTest {

    private OrderRepository repository;
    private OrderEventOutbox outbox;
    private OrderService service;

    private final UUID tenantId = UUID.randomUUID();

    @BeforeEach
    void setUp() {

        repository = mock(OrderRepository.class);
        outbox = mock(OrderEventOutbox.class);

        service = new OrderService(repository, outbox);

        when(repository.save(any(Order.class)))
                .thenAnswer(invocation ->
                        invocation.getArgument(0));
    }

    @Test
    void shouldPersistOrderCreatedEvent() {

        var order = service.createOrder(
                new CreateOrderCommand(
                        tenantId, "REF", "SKU", 10));

        ArgumentCaptor<EventEnvelope<?>> captor =
                ArgumentCaptor.captor();

        verify(outbox).append(captor.capture());

        var event = captor.getValue();

        assertEquals(EventType.ORDER_CREATED, event.eventType());
        assertEquals(tenantId, event.tenantId());
        assertEquals(order.getId(), event.aggregateId());
        assertEquals(order.getId(), event.correlationId());

        var payload =
                (OrderCreatedPayload) event.payload();

        assertEquals(order.getId(), payload.orderId());
        assertEquals("SKU", payload.sku());
        assertEquals(10, payload.quantity());
    }

    @Test
    void shouldPersistOrderBeforeAppendingEvent() {

        service.createOrder(
                new CreateOrderCommand(
                        tenantId, "REF", "SKU", 10));

        var ordered = inOrder(repository, outbox);

        ordered.verify(repository).save(any(Order.class));
        ordered.verify(outbox).append(any());
    }

    @Test
    void shouldNotAppendEventWhenOrderPersistenceFails() {

        when(repository.save(any()))
                .thenThrow(new IllegalStateException());

        assertThrows(
                IllegalStateException.class,
                () -> service.createOrder(
                        new CreateOrderCommand(
                                tenantId, "REF", "SKU", 10))
        );

        verifyNoInteractions(outbox);
    }

    @Test
    void shouldNotPublishLegacyOrderEvent() {

        service.createOrder(
                new CreateOrderCommand(tenantId, "REF"));

        verifyNoInteractions(outbox);
    }

    @Test
    void shouldRejectProductOrderWithoutPersistentOutbox() {

        var localService = new OrderService(repository);

        assertThrows(
                IllegalStateException.class,
                () -> localService.createOrder(
                        new CreateOrderCommand(
                                tenantId, "REF", "SKU", 10))
        );

        verifyNoInteractions(repository);
    }

    @Test
    void shouldPropagateOutboxPersistenceFailure() {

        doThrow(new IllegalStateException())
                .when(outbox).append(any());

        assertThrows(
                IllegalStateException.class,
                () -> service.createOrder(
                        new CreateOrderCommand(
                                tenantId, "REF", "SKU", 10))
        );
    }
}
