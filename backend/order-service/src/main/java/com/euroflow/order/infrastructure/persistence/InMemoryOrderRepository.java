package com.euroflow.order.infrastructure.persistence;

import com.euroflow.order.domain.Order;
import com.euroflow.order.domain.OrderRepository;

import org.springframework.stereotype.Repository;
import org.springframework.context.annotation.Profile;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Repository
@Profile("!postgres")
public class InMemoryOrderRepository implements OrderRepository {

    private final Map<UUID, Order> orders = new ConcurrentHashMap<>();

    @Override
    public Order save(Order order) {
        orders.put(order.getId(), order);
        return order;
    }

    @Override
    public Optional<Order> findByIdAndTenantId(UUID id, UUID tenantId) {
        return Optional.ofNullable(orders.get(id))
            .filter(order -> order.getTenantId().equals(tenantId));
    }

    @Override
    public List<Order> findAllByTenantId(UUID tenantId) {
        return orders.values()
            .stream()
            .filter(order -> order.getTenantId().equals(tenantId))
            .toList();
    }
}
