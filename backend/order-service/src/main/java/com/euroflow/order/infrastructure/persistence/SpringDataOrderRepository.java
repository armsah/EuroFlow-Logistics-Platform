package com.euroflow.order.infrastructure.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SpringDataOrderRepository
        extends JpaRepository<OrderEntity, UUID> {

    Optional<OrderEntity> findByIdAndTenantId(
            UUID id,
            UUID tenantId
    );

    List<OrderEntity> findAllByTenantIdOrderByCreatedAtDesc(
            UUID tenantId
    );
}
