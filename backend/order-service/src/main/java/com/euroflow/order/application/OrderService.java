package com.euroflow.order.application;

import com.euroflow.order.domain.Order;
import com.euroflow.order.domain.OrderRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public class OrderService {

    private final OrderRepository orderRepository;

    public OrderService(OrderRepository orderRepository) {
        this.orderRepository = orderRepository;
    }

    public Order createOrder(CreateOrderCommand command) {
        Order order = new Order(
            command.tenantId(),
            command.customerReference()
        );

        return orderRepository.save(order);
    }

    public Optional<Order> getOrder(UUID id, UUID tenantId) {
        return orderRepository.findByIdAndTenantId(id, tenantId);
    }

    public List<Order> getOrders(UUID tenantId) {
        return orderRepository.findAllByTenantId(tenantId);
    } 
}