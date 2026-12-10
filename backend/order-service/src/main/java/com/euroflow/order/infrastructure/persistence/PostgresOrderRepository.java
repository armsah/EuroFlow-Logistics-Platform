package com.euroflow.order.infrastructure.persistence;

import com.euroflow.order.domain.Order;
import com.euroflow.order.domain.OrderRepository;

import org.springframework.context.annotation.Profile;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

@Repository
@Profile("postgres")
public class PostgresOrderRepository implements OrderRepository {

    private final SpringDataOrderRepository repository;

    public PostgresOrderRepository(
            SpringDataOrderRepository repository
    ) {
        this.repository = repository;
    }

    @Override
    @Transactional
    public Order save(Order order) {

        if (order.getVersion() == null) {
            return repository
                    .saveAndFlush(OrderEntity.fromDomain(order))
                    .toDomain();
        }

        OrderEntity entity = repository
                .findByIdAndTenantId(
                        order.getId(),
                        order.getTenantId()
                )
                .orElseThrow(() ->
                        new ObjectOptimisticLockingFailureException(
                                OrderEntity.class,
                                order.getId()
                        )
                );

        if (!Objects.equals(
                entity.getVersion(),
                order.getVersion()
        )) {
            throw new ObjectOptimisticLockingFailureException(
                    OrderEntity.class,
                    order.getId()
            );
        }

        entity.updateStatus(order.getStatus());

        return repository.saveAndFlush(entity).toDomain();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Order> findByIdAndTenantId(
            UUID id,
            UUID tenantId
    ) {
        return repository
                .findByIdAndTenantId(id, tenantId)
                .map(OrderEntity::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Order> findAllByTenantId(UUID tenantId) {
        return repository
                .findAllByTenantIdOrderByCreatedAtDesc(tenantId)
                .stream()
                .map(OrderEntity::toDomain)
                .toList();
    }
}
