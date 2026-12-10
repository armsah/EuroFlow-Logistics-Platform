package com.euroflow.inventory.infrastructure.persistence;

import com.euroflow.inventory.domain.InventoryItem;
import com.euroflow.inventory.domain.InventoryRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@Testcontainers
class PostgresInventoryRepositoryTest {

    @Container
    static final PostgreSQLContainer postgres =
            new PostgreSQLContainer("postgres:17-alpine")
                    .withDatabaseName("inventory_test")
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
    void shouldPersistInventoryItem() {

        InventoryItem saved = createItem(
                tenantId,
                "SKU-001",
                100
        );

        assertNotNull(saved.getId());
        assertEquals(0L, saved.getVersion());
        assertEquals(100, saved.getAvailableQuantity());
    }

    @Test
    void shouldRetrieveInventoryById() {

        InventoryItem saved = createItem(
                tenantId,
                "SKU-001",
                100
        );

        InventoryItem result = repository
                .findByIdAndTenantId(
                        saved.getId(),
                        tenantId
                )
                .orElseThrow();

        assertEquals(saved.getId(), result.getId());
        assertEquals("SKU-001", result.getSku());
    }

    @Test
    void shouldRetrieveInventoryBySku() {

        createItem(tenantId, "SKU-001", 100);

        InventoryItem result = repository
                .findByTenantIdAndSku(
                        tenantId,
                        "SKU-001"
                )
                .orElseThrow();

        assertEquals(100, result.getTotalQuantity());
    }

    @Test
    void shouldIsolateInventoryByTenant() {

        InventoryItem saved = createItem(
                tenantId,
                "SKU-001",
                100
        );

        UUID otherTenant = UUID.randomUUID();

        assertTrue(
                repository.findByIdAndTenantId(
                        saved.getId(),
                        otherTenant
                ).isEmpty()
        );

        assertTrue(
                repository.findByTenantIdAndSku(
                        otherTenant,
                        "SKU-001"
                ).isEmpty()
        );
    }

    @Test
    void shouldListOnlyTenantInventory() {

        createItem(tenantId, "SKU-001", 100);
        createItem(tenantId, "SKU-002", 200);

        createItem(
                UUID.randomUUID(),
                "SKU-003",
                300
        );

        assertEquals(
                2,
                repository.findAllByTenantId(tenantId).size()
        );
    }

    @Test
    void shouldRejectDuplicateTenantSku() {

        createItem(tenantId, "SKU-001", 100);

        assertThrows(
                DataIntegrityViolationException.class,
                () -> createItem(
                        tenantId,
                        "SKU-001",
                        200
                )
        );
    }

    @Test
    void shouldAllowSameSkuForDifferentTenants() {

        createItem(tenantId, "SKU-001", 100);

        InventoryItem result = createItem(
                UUID.randomUUID(),
                "SKU-001",
                200
        );

        assertEquals(200, result.getTotalQuantity());
    }

    @Test
    void shouldPersistStockReservation() {

        InventoryItem item = createItem(
                tenantId,
                "SKU-001",
                100
        );

        item.reserve(30);

        InventoryItem updated = repository.save(item);

        assertEquals(30, updated.getReservedQuantity());
        assertEquals(70, updated.getAvailableQuantity());
        assertEquals(1L, updated.getVersion());

        InventoryItem retrieved = repository
                .findByIdAndTenantId(
                        item.getId(),
                        tenantId
                )
                .orElseThrow();

        assertEquals(30, retrieved.getReservedQuantity());
    }

    @Test
    void shouldRejectStaleInventoryUpdate() {

        InventoryItem first = createItem(
                tenantId,
                "SKU-001",
                100
        );

        InventoryItem stale = repository
                .findByIdAndTenantId(
                        first.getId(),
                        tenantId
                )
                .orElseThrow();

        first.reserve(30);

        repository.save(first);

        stale.reserve(20);

        assertThrows(
                OptimisticLockingFailureException.class,
                () -> repository.save(stale)
        );
    }

    @Test
    void shouldEnforceDatabaseQuantityConstraint() {

        InventoryItem item = createItem(
                tenantId,
                "SKU-001",
                100
        );

        assertThrows(
                DataIntegrityViolationException.class,
                () -> jdbcTemplate.update(
                        """
                        UPDATE inventory_items
                        SET reserved_quantity = 101
                        WHERE id = ?
                        """,
                        item.getId()
                )
        );
    }

    @Test
    void shouldPersistCompleteInventoryLifecycle() {

        InventoryItem item = createItem(
                tenantId,
                "SKU-001",
                100
        );

        item.reserve(40);
        item = repository.save(item);

        item.release(10);
        item = repository.save(item);

        item.replenish(20);
        item = repository.save(item);

        item.consumeReserved(30);
        item = repository.save(item);

        assertEquals(90, item.getTotalQuantity());
        assertEquals(0, item.getReservedQuantity());
        assertEquals(90, item.getAvailableQuantity());
        assertEquals(4L, item.getVersion());
    }

    private InventoryItem createItem(
            UUID tenant,
            String sku,
            int quantity) {

        return repository.save(
                new InventoryItem(
                        tenant,
                        sku,
                        quantity
                )
        );
    }
}
