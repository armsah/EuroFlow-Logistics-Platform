package com.euroflow.order.infrastructure.persistence;

import com.euroflow.order.domain.Order;
import com.euroflow.order.domain.OrderRepository;
import com.euroflow.order.domain.OrderStatus;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@Testcontainers
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.NONE
)
@ActiveProfiles("postgres")
class PostgresOrderRepositoryTest {

    @Container
    static final PostgreSQLContainer postgres =
            new PostgreSQLContainer("postgres:17-alpine")
                    .withDatabaseName("euroflow_test")
                    .withUsername("test_user")
                    .withPassword("test_password");

    @DynamicPropertySource
    static void configureDatabase(
            DynamicPropertyRegistry registry
    ) {
        registry.add(
                "spring.datasource.url",
                postgres::getJdbcUrl
        );

        registry.add(
                "spring.datasource.username",
                postgres::getUsername
        );

        registry.add(
                "spring.datasource.password",
                postgres::getPassword
        );
    }

    @Autowired
    private OrderRepository repository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private UUID tenantA;
    private UUID tenantB;

    @BeforeEach
    void setUp() {
        jdbcTemplate.update("DELETE FROM orders");

        tenantA = UUID.randomUUID();
        tenantB = UUID.randomUUID();
    }

    @Test
    void shouldUsePostgresRepository() {
        assertInstanceOf(
                PostgresOrderRepository.class,
                repository
        );
    }

    @Test
    void shouldApplyFlywayMigration() {
        Integer count = jdbcTemplate.queryForObject(
                """
                SELECT COUNT(*)
                FROM flyway_schema_history
                WHERE version = '1'
                AND success = true
                """,
                Integer.class
        );

        assertEquals(1, count);
    }

    @Test
    void shouldPersistNewOrder() {
        Order order = new Order(tenantA, "REF-001");

        Order saved = repository.save(order);

        assertEquals(order.getId(), saved.getId());
        assertEquals(tenantA, saved.getTenantId());
        assertEquals("REF-001", saved.getCustomerReference());
        assertEquals(OrderStatus.CREATED, saved.getStatus());
        assertEquals(0L, saved.getVersion());
    }

    @Test
    void shouldRetrievePersistedOrder() {
        Order saved = repository.save(
                new Order(tenantA, "REF-002")
        );

        Order retrieved = repository
                .findByIdAndTenantId(saved.getId(), tenantA)
                .orElseThrow();

        assertEquals(saved.getId(), retrieved.getId());
        assertEquals(saved.getTenantId(), retrieved.getTenantId());
        assertEquals(
                saved.getCustomerReference(),
                retrieved.getCustomerReference()
        );
        assertEquals(saved.getStatus(), retrieved.getStatus());
        assertEquals(saved.getVersion(), retrieved.getVersion());

        long timestampDifference = Math.abs(
                ChronoUnit.NANOS.between(
                        saved.getCreatedAt(),
                        retrieved.getCreatedAt()
                )
        );

        assertTrue(timestampDifference < 1_000);
    }

    @Test
    void shouldRejectCrossTenantRetrieval() {
        Order saved = repository.save(
                new Order(tenantA, "REF-003")
        );

        assertTrue(
                repository.findByIdAndTenantId(
                        saved.getId(),
                        tenantB
                ).isEmpty()
        );
    }

    @Test
    void shouldReturnEmptyForUnknownOrder() {
        assertTrue(
                repository.findByIdAndTenantId(
                        UUID.randomUUID(),
                        tenantA
                ).isEmpty()
        );
    }

    @Test
    void shouldReturnOnlyOrdersForRequestedTenant() {
        repository.save(new Order(tenantA, "A-001"));
        repository.save(new Order(tenantA, "A-002"));
        repository.save(new Order(tenantB, "B-001"));

        List<Order> orders = repository.findAllByTenantId(
                tenantA
        );

        assertEquals(2, orders.size());

        assertTrue(
                orders.stream().allMatch(
                        order -> tenantA.equals(order.getTenantId())
                )
        );
    }

    @Test
    void shouldReturnEmptyListForTenantWithoutOrders() {
        repository.save(new Order(tenantA, "REF-004"));

        assertTrue(
                repository.findAllByTenantId(tenantB).isEmpty()
        );
    }

    @Test
    void shouldPersistLifecycleStatusChanges() {
        Order order = repository.save(
                new Order(tenantA, "REF-005")
        );

        order.reserveInventory();

        Order updated = repository.save(order);

        Order retrieved = repository
                .findByIdAndTenantId(updated.getId(), tenantA)
                .orElseThrow();

        assertEquals(
                OrderStatus.INVENTORY_RESERVED,
                retrieved.getStatus()
        );
    }

    @Test
    void shouldIncrementVersionAfterUpdate() {
        Order order = repository.save(
                new Order(tenantA, "REF-006")
        );

        assertEquals(0L, order.getVersion());

        order.reserveInventory();
        order = repository.save(order);

        assertEquals(1L, order.getVersion());

        order.createShipment();
        order = repository.save(order);

        assertEquals(2L, order.getVersion());
    }

    @Test
    void shouldPersistCompleteOrderLifecycle() {
        Order order = repository.save(
                new Order(tenantA, "REF-007")
        );

        order.reserveInventory();
        order = repository.save(order);

        order.createShipment();
        order = repository.save(order);

        order.ship();
        order = repository.save(order);

        order.deliver();
        order = repository.save(order);

        Order retrieved = repository
                .findByIdAndTenantId(order.getId(), tenantA)
                .orElseThrow();

        assertEquals(
                OrderStatus.DELIVERED,
                retrieved.getStatus()
        );

        assertEquals(4L, retrieved.getVersion());
    }

    @Test
    void shouldNotDuplicateOrderAfterUpdate() {
        Order order = repository.save(
                new Order(tenantA, "REF-008")
        );

        order.cancel();
        repository.save(order);

        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM orders WHERE id = ?",
                Integer.class,
                order.getId()
        );

        assertEquals(1, count);
    }
}