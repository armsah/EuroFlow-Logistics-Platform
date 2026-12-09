package com.euroflow.order.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OrderRepository {

    Order save(Order order);

    Optional<Order> findByIdAndTenantId(UUID id, UUID tenantId);

    List<Order> findAllByTenantId(UUID tenantId);
}
