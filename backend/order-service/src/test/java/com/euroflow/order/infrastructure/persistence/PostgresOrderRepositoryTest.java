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
import org.springframework.dao.OptimisticLockingFailureException;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@Testcontainers
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.NONE
)
@ActiveProfiles({"postgres", "test"})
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

    @MockitoBean
    private JwtDecoder jwtDecoder;

    private UUID tenantA;
    private UUID tenantB;

    @BeforeEach
    void setUp() {
        jdbcTemplate.update("DELETE FROM order_sagas");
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

    @Test
    void shouldRejectStaleOrderVersion() {
        Order saved = repository.save(
            new Order(tenantA, "CONCURRENT-001")
        );

        Order first = repository
            .findByIdAndTenantId(saved.getId(), tenantA)
            .orElseThrow();

        Order second = repository
            .findByIdAndTenantId(saved.getId(), tenantA)
            .orElseThrow();

        first.reserveInventory();
        repository.save(first);

        second.cancel();

        assertThrows(
            OptimisticLockingFailureException.class,
            () -> repository.save(second)
        );
    }

    @Test
    void shouldPreserveSuccessfulUpdateAfterConflict() {
        Order saved = repository.save(
            new Order(tenantA, "CONCURRENT-002")
        );

        Order first = repository
            .findByIdAndTenantId(saved.getId(), tenantA)
            .orElseThrow();

        Order second = repository
            .findByIdAndTenantId(saved.getId(), tenantA)
            .orElseThrow();

        first.reserveInventory();
        repository.save(first);

        second.rejectInventory();

        assertThrows(
            OptimisticLockingFailureException.class,
            () -> repository.save(second)
        );

        Order persisted = repository
            .findByIdAndTenantId(saved.getId(), tenantA)
            .orElseThrow();

        assertEquals(
            OrderStatus.INVENTORY_RESERVED,
            persisted.getStatus()
        );

        assertEquals(1L, persisted.getVersion());
    }

    @Test
    void shouldPreventCrossTenantOrderModification() {
        Order saved = repository.save(
            new Order(tenantA, "TENANT-UPDATE-001")
        );

        Order forged = Order.rehydrate(
            saved.getId(),
            tenantB,
            saved.getCustomerReference(),
            saved.getStatus(),
            saved.getCreatedAt(),
            saved.getVersion()
        );

        forged.cancel();

        assertThrows(
            OptimisticLockingFailureException.class,
            () -> repository.save(forged)
        );

        Order persisted = repository
            .findByIdAndTenantId(saved.getId(), tenantA)
            .orElseThrow();

        assertEquals(OrderStatus.CREATED, persisted.getStatus());
        assertEquals(tenantA, persisted.getTenantId());
        assertEquals(0L, persisted.getVersion());
    }

    @Test
    void shouldRejectUpdateForNonexistentOrder() {
        Order nonexistent = Order.rehydrate(
            UUID.randomUUID(),
            tenantA,
            "MISSING-001",
            OrderStatus.CREATED,
            java.time.Instant.now(),
            0L
        );

        nonexistent.cancel();

        assertThrows(
            OptimisticLockingFailureException.class,
            () -> repository.save(nonexistent)
        );
    }

    @Test
    void shouldAllowUpdateUsingLatestVersion() {
        Order order = repository.save(
            new Order(tenantA, "RETRY-001")
        );

        order.reserveInventory();
        repository.save(order);

        Order latest = repository
            .findByIdAndTenantId(order.getId(), tenantA)
            .orElseThrow();

        latest.createShipment();

        Order updated = repository.save(latest);

        assertEquals(
            OrderStatus.SHIPMENT_CREATED,
            updated.getStatus()
        );

        assertEquals(2L, updated.getVersion());
    }

    @Test
    void shouldAllowOnlyOneConcurrentUpdate() throws Exception {
        Order saved = repository.save(
            new Order(tenantA, "CONCURRENT-003")
        );

        Order first = repository
            .findByIdAndTenantId(saved.getId(), tenantA)
            .orElseThrow();

        Order second = repository
            .findByIdAndTenantId(saved.getId(), tenantA)
            .orElseThrow();

        first.reserveInventory();
        second.cancel();

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);

        ExecutorService executor = Executors.newFixedThreadPool(2);

        try {
            Future<Boolean> firstResult = executor.submit(
                () -> attemptConcurrentUpdate(first, ready, start)
            );

            Future<Boolean> secondResult = executor.submit(
                () -> attemptConcurrentUpdate(second, ready, start)
            );

            assertTrue(ready.await(10, TimeUnit.SECONDS));

            start.countDown();

            boolean firstSucceeded = firstResult.get(
                30, TimeUnit.SECONDS
            );

            boolean secondSucceeded = secondResult.get(
                30, TimeUnit.SECONDS
            );

            assertNotEquals(firstSucceeded, secondSucceeded);

            Order persisted = repository
                .findByIdAndTenantId(saved.getId(), tenantA)
                .orElseThrow();

            assertEquals(1L, persisted.getVersion());

            assertEquals(
                firstSucceeded
                        ? OrderStatus.INVENTORY_RESERVED
                        : OrderStatus.CANCELLED,
                persisted.getStatus()
            );

        } finally {
            start.countDown();
            executor.shutdownNow();
        }
    }

    private boolean attemptConcurrentUpdate(
        Order order,
        CountDownLatch ready,
        CountDownLatch start
    ) throws InterruptedException {

        ready.countDown();

        if (!start.await(10, TimeUnit.SECONDS)) {
            throw new IllegalStateException(
                "Concurrent update synchronization timed out"
            );
        }

        try {
            repository.save(order);
            return true;
        } catch (OptimisticLockingFailureException exception) {
            return false;
        }
    }

    @Test
    void shouldNotIncrementVersionWithoutChanges() {
        Order saved = repository.save(
            new Order(tenantA, "VERSION-001")
        );

        Order unchanged = repository.save(saved);

        assertEquals(saved.getVersion(), unchanged.getVersion());
        assertEquals(OrderStatus.CREATED, unchanged.getStatus());
    }
}
