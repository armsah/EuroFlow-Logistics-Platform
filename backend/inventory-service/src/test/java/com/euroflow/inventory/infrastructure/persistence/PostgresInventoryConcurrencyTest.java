package com.euroflow.inventory.infrastructure.persistence;

import com.euroflow.inventory.domain.InventoryItem;
import com.euroflow.inventory.domain.InventoryRepository;
import com.euroflow.inventory.domain.InsufficientStockException;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

@SpringBootTest
@Testcontainers
class PostgresInventoryConcurrencyTest {

    @Container
    static final PostgreSQLContainer postgres =
            new PostgreSQLContainer("postgres:17-alpine")
                    .withDatabaseName("inventory_concurrency_test")
                    .withUsername("test")
                    .withPassword("test");

    @DynamicPropertySource
    static void configureDatabase(
            DynamicPropertyRegistry registry) {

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

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @Autowired
    private InventoryRepository repository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private UUID tenantId;

    @BeforeEach
    void setUp() {

        jdbcTemplate.update(
                "DELETE FROM inventory_items"
        );

        tenantId = UUID.randomUUID();
    }

    @Test
    void shouldAllowOnlyOneConcurrentReservation()
            throws Exception {

        InventoryItem item = createItem(100);

        CyclicBarrier barrier = new CyclicBarrier(2);

        Callable<Boolean> reservation = () -> {

            InventoryItem snapshot = repository
                    .findByIdAndTenantId(
                            item.getId(),
                            tenantId
                    )
                    .orElseThrow();

            snapshot.reserve(80);

            barrier.await(10, TimeUnit.SECONDS);

            try {

                repository.save(snapshot);

                return true;

            } catch (OptimisticLockingFailureException exception) {

                return false;
            }
        };

        ExecutorService executor =
                Executors.newFixedThreadPool(2);

        try {

            Future<Boolean> first =
                    executor.submit(reservation);

            Future<Boolean> second =
                    executor.submit(reservation);

            boolean firstSucceeded =
                    first.get(30, TimeUnit.SECONDS);

            boolean secondSucceeded =
                    second.get(30, TimeUnit.SECONDS);

            assertNotEquals(
                    firstSucceeded,
                    secondSucceeded
            );

        } finally {

            executor.shutdownNow();
        }

        InventoryItem persisted = reload(item);

        assertEquals(100, persisted.getTotalQuantity());
        assertEquals(80, persisted.getReservedQuantity());
        assertEquals(20, persisted.getAvailableQuantity());
        assertEquals(1L, persisted.getVersion());
    }

    @Test
    void shouldPreventOversellingAfterRetry() {

        InventoryItem item = createItem(100);

        InventoryItem first = reload(item);
        InventoryItem stale = reload(item);

        first.reserve(80);

        repository.save(first);

        stale.reserve(80);

        assertThrows(
                OptimisticLockingFailureException.class,
                () -> repository.save(stale)
        );

        InventoryItem latest = reload(item);

        assertThrows(
                InsufficientStockException.class,
                () -> latest.reserve(80)
        );

        assertEquals(
                20,
                reload(item).getAvailableQuantity()
        );
    }

    @Test
    void shouldAllowRetryWhenStockRemainsAvailable() {

        InventoryItem item = createItem(100);

        InventoryItem first = reload(item);
        InventoryItem stale = reload(item);

        first.reserve(30);

        repository.save(first);

        stale.reserve(20);

        assertThrows(
                OptimisticLockingFailureException.class,
                () -> repository.save(stale)
        );

        InventoryItem latest = reload(item);

        latest.reserve(20);

        InventoryItem updated = repository.save(latest);

        assertEquals(50, updated.getReservedQuantity());
        assertEquals(50, updated.getAvailableQuantity());
        assertEquals(2L, updated.getVersion());
    }

    @Test
    void shouldRejectForgedTenantUpdate() {

        InventoryItem item = createItem(100);

        InventoryItem forged = InventoryItem.rehydrate(
                item.getId(),
                UUID.randomUUID(),
                item.getSku(),
                item.getTotalQuantity(),
                item.getReservedQuantity(),
                item.getCreatedAt(),
                item.getVersion()
        );

        forged.reserve(50);

        assertThrows(
                OptimisticLockingFailureException.class,
                () -> repository.save(forged)
        );

        assertEquals(
                0,
                reload(item).getReservedQuantity()
        );
    }

    @Test
    void shouldRejectConcurrentDuplicateSkuCreation()
            throws Exception {

        CyclicBarrier barrier = new CyclicBarrier(2);

        Callable<Boolean> creation = () -> {

            InventoryItem item = new InventoryItem(
                    tenantId,
                    "SKU-DUPLICATE",
                    100
            );

            barrier.await(10, TimeUnit.SECONDS);

            try {

                repository.save(item);

                return true;

            } catch (DataIntegrityViolationException exception) {

                return false;
            }
        };

        ExecutorService executor =
                Executors.newFixedThreadPool(2);

        try {

            Future<Boolean> first =
                    executor.submit(creation);

            Future<Boolean> second =
                    executor.submit(creation);

            assertNotEquals(
                    first.get(30, TimeUnit.SECONDS),
                    second.get(30, TimeUnit.SECONDS)
            );

        } finally {

            executor.shutdownNow();
        }

        assertEquals(
                1,
                repository.findAllByTenantId(tenantId).size()
        );
    }

    private InventoryItem createItem(int quantity) {

        return repository.save(
                new InventoryItem(
                        tenantId,
                        "SKU-001",
                        quantity
                )
        );
    }

    private InventoryItem reload(InventoryItem item) {

        return repository.findByIdAndTenantId(
                item.getId(),
                tenantId
        ).orElseThrow();
    }
}
