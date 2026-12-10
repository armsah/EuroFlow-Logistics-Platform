package com.euroflow.order.infrastructure.persistence;

import com.euroflow.order.domain.Order;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InMemoryOrderRepositoryTest {

    private InMemoryOrderRepository repository;

    private UUID tenantA;
    private UUID tenantB;

    @BeforeEach
    void setUp() {
        repository = new InMemoryOrderRepository();
        tenantA = UUID.randomUUID();
        tenantB = UUID.randomUUID();
    }

    @Test
    void shouldSaveOrder() {

        Order order = new Order(tenantA, "REF-001");

        Order savedOrder = repository.save(order);

        assertEquals(order.getId(), savedOrder.getId());
    }

    @Test
    void shouldRetrieveOrderForCorrectTenant() {

        Order order = repository.save(new Order(tenantA, "REF-001"));

        Optional<Order> result =
                repository.findByIdAndTenantId(order.getId(), tenantA);

        assertTrue(result.isPresent());
        assertEquals(order.getId(), result.orElseThrow().getId());
    }

    @Test
    void shouldPreventCrossTenantOrderRetrieval() {

        Order order = repository.save(new Order(tenantA, "REF-001"));

        Optional<Order> result =
                repository.findByIdAndTenantId(order.getId(), tenantB);

        assertTrue(result.isEmpty());
    }

    @Test
    void shouldReturnEmptyForUnknownOrder() {

        Optional<Order> result =
                repository.findByIdAndTenantId(UUID.randomUUID(), tenantA);

        assertTrue(result.isEmpty());
    }

    @Test
    void shouldRetrieveOnlyOrdersBelongingToRequestedTenant() {

        repository.save(new Order(tenantA, "REF-A001"));
        repository.save(new Order(tenantA, "REF-A002"));
        repository.save(new Order(tenantB, "REF-B001"));

        List<Order> orders = repository.findAllByTenantId(tenantA);

        assertEquals(2, orders.size());

        assertTrue(
                orders.stream()
                        .allMatch(order -> tenantA.equals(order.getTenantId()))
        );
    }

    @Test
    void shouldReturnEmptyListForTenantWithoutOrders() {

        repository.save(new Order(tenantA, "REF-001"));

        List<Order> orders = repository.findAllByTenantId(tenantB);

        assertTrue(orders.isEmpty());
    }

    @Test
    void shouldNotDuplicateOrderWhenSavedAgain() {

        Order order = new Order(tenantA, "REF-001");

        repository.save(order);
        repository.save(order);

        assertEquals(1, repository.findAllByTenantId(tenantA).size());
    }
}
