package com.euroflow.order.application;

import com.euroflow.order.domain.Order;
import com.euroflow.order.domain.OrderRepository;
import com.euroflow.order.domain.OrderStatus;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.any;

@ExtendWith(MockitoExtension.class)
class OrderServiceTest {

    @Mock
    private OrderRepository orderRepository;

    @InjectMocks
    private OrderService orderService;

    private final UUID tenantId = UUID.randomUUID();

    @Test
    void shouldCreateOrder() {
        CreateOrderCommand command =
            new CreateOrderCommand(tenantId, "REF-001");

        when(orderRepository.save(any(Order.class)))
            .thenAnswer(invocation -> invocation.getArgument(0));

        Order result = orderService.createOrder(command);

        assertNotNull(result.getId());
        assertEquals(tenantId, result.getTenantId());
        assertEquals("REF-001", result.getCustomerReference());
        assertEquals(OrderStatus.CREATED, result.getStatus());

        verify(orderRepository).save(any(Order.class));
    }

    @Test
    void shouldRetrieveOrderByIdAndTenantId() {
        Order order = new Order(tenantId, "REF-001");

        when(orderRepository.findByIdAndTenantId(
            order.getId(), tenantId))
            .thenReturn(Optional.of(order));

        Optional<Order> result = 
            orderService.getOrder(order.getId(), tenantId);

        assertTrue(result.isPresent());
        assertEquals(order.getId(), result.get().getId());

        verify(orderRepository)
            .findByIdAndTenantId(order.getId(), tenantId); 
    }

    @Test
    void shouldReturnEmptyWhenOrderDoesNotExist() {
        UUID orderId = UUID.randomUUID();

        when(orderRepository.findByIdAndTenantId(orderId, tenantId))
            .thenReturn(Optional.empty());

        assertTrue(orderService.getOrder(orderId, tenantId).isEmpty());
    }

    @Test
    void shouldRetrieveOrdersByTenantId() {
        Order order = new Order(tenantId, "REF-001");

        when(orderRepository.findAllByTenantId(tenantId))
            .thenReturn(List.of(order));

        List<Order> result = orderService.getOrders(tenantId);

        assertEquals(1, result.size());
        assertEquals(tenantId, result.getFirst().getTenantId());

        verify(orderRepository).findAllByTenantId(tenantId);
    }

    @Test
    void shouldRejectInvalidOrderWithoutSaving() {
        CreateOrderCommand command =
            new CreateOrderCommand(tenantId, "");

        assertThrows(IllegalArgumentException.class,
            () -> orderService.createOrder(command));
        
        verifyNoInteractions(orderRepository);
    }
}
