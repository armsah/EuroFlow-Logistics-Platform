package com.euroflow.shipment.infrastructure.persistence;

import com.euroflow.shipment.domain.Shipment;
import com.euroflow.shipment.domain.ShipmentRepository;
import com.euroflow.shipment.domain.ShipmentStatus;
import com.euroflow.shipment.domain.TrackingNumberGenerator;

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
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@Testcontainers
class PostgresShipmentRepositoryTest {

    @Container
    static PostgreSQLContainer postgres =
            new PostgreSQLContainer("postgres:17-alpine")
                    .withDatabaseName("shipment_repository_test")
                    .withUsername("test")
                    .withPassword("test");

    @Autowired
    private ShipmentRepository repository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    private UUID tenantId;
    private UUID orderId;

    @DynamicPropertySource
    static void configureDatabase(DynamicPropertyRegistry registry) {

        registry.add("spring.datasource.url", postgres::getJdbcUrl);

        registry.add(
                "spring.datasource.username",
                postgres::getUsername
        );

        registry.add(
                "spring.datasource.password",
                postgres::getPassword
        );
    }

    @BeforeEach
    void setUp() {

        jdbcTemplate.update("DELETE FROM shipments");

        tenantId = UUID.randomUUID();

        orderId = UUID.randomUUID();
    }

    private Shipment createShipment() {

        return repository.save(
                new Shipment(
                        tenantId,
                        orderId,
                        TrackingNumberGenerator.generate()
                )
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
    void shouldPersistShipment() {

        Shipment result = createShipment();

        assertNotNull(result.getId());
        assertEquals(tenantId, result.getTenantId());
        assertEquals(orderId, result.getOrderId());
        assertEquals(ShipmentStatus.CREATED, result.getStatus());
        assertEquals(0L, result.getVersion());
    }

    @Test
    void shouldRetrieveShipmentById() {

        Shipment saved = createShipment();

        Shipment result = repository.findByIdAndTenantId(
                saved.getId(), tenantId
        ).orElseThrow();

        assertEquals(saved.getId(), result.getId());
        assertEquals(saved.getTrackingNumber(), result.getTrackingNumber());
    }

    @Test
    void shouldRetrieveShipmentByOrder() {

        Shipment saved = createShipment();

        assertEquals(
                saved.getId(),
                repository.findByTenantIdAndOrderId(
                        tenantId, orderId
                ).orElseThrow().getId()
        );
    }

    @Test
    void shouldRetrieveShipmentByTrackingNumber() {

        Shipment saved = createShipment();

        assertEquals(
                saved.getId(),
                repository.findByTenantIdAndTrackingNumber(
                        tenantId,
                        saved.getTrackingNumber()
                ).orElseThrow().getId()
        );
    }

    @Test
    void shouldEnforceTenantIsolation() {

        Shipment saved = createShipment();

        UUID otherTenant = UUID.randomUUID();

        assertTrue(
                repository.findByIdAndTenantId(
                        saved.getId(), otherTenant
                ).isEmpty()
        );

        assertTrue(
                repository.findByTenantIdAndOrderId(
                        otherTenant, orderId
                ).isEmpty()
        );

        assertTrue(
                repository.findByTenantIdAndTrackingNumber(
                        otherTenant,
                        saved.getTrackingNumber()
                ).isEmpty()
        );

        assertTrue(
                repository.findAllByTenantId(otherTenant).isEmpty()
        );
    }

    @Test
    void shouldListOnlyTenantShipments() {

        createShipment();

        repository.save(
                new Shipment(
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        TrackingNumberGenerator.generate()
                )
        );

        assertEquals(
                1,
                repository.findAllByTenantId(tenantId).size()
        );
    }

    @Test
    void shouldRejectDuplicateOrderShipment() {

        createShipment();

        assertThrows(
                DataIntegrityViolationException.class,
                () -> repository.save(
                        new Shipment(
                                tenantId,
                                orderId,
                                TrackingNumberGenerator.generate()
                        )
                )
        );
    }

    @Test
    void shouldRejectDuplicateTrackingNumber() {

        Shipment saved = createShipment();

        assertThrows(
                DataIntegrityViolationException.class,
                () -> repository.save(
                        new Shipment(
                                tenantId,
                                UUID.randomUUID(),
                                saved.getTrackingNumber()
                        )
                )
        );
    }

    @Test
    void shouldAllowSameOrderIdAcrossDifferentTenants() {

        createShipment();

        Shipment other = repository.save(
                new Shipment(
                        UUID.randomUUID(),
                        orderId,
                        TrackingNumberGenerator.generate()
                )
        );

        assertNotNull(other.getId());
    }

    @Test
    void shouldIncrementVersionAfterUpdate() {

        Shipment saved = createShipment();

        saved.prepareForDispatch();

        Shipment updated = repository.save(saved);

        assertEquals(1L, updated.getVersion());

        assertEquals(
                ShipmentStatus.READY_FOR_DISPATCH,
                updated.getStatus()
        );
    }

    @Test
    void shouldRejectStaleVersion() {

        Shipment saved = createShipment();

        Shipment first = repository.findByIdAndTenantId(
                saved.getId(), tenantId
        ).orElseThrow();

        Shipment second = repository.findByIdAndTenantId(
                saved.getId(), tenantId
        ).orElseThrow();

        first.prepareForDispatch();

        repository.save(first);

        second.cancel();

        assertThrows(
                OptimisticLockingFailureException.class,
                () -> repository.save(second)
        );
    }

    @Test
    void shouldRejectInvalidDatabaseStatus() {

        Shipment saved = createShipment();

        assertThrows(
                DataIntegrityViolationException.class,
                () -> jdbcTemplate.update(
                        "UPDATE shipments SET status = ? WHERE id = ?",
                        "INVALID",
                        saved.getId()
                )
        );
    }

    @Test
    void shouldPersistCompleteShipmentLifecycle() {

        Shipment shipment = createShipment();

        shipment.prepareForDispatch();
        shipment = repository.save(shipment);

        shipment.dispatch();
        shipment = repository.save(shipment);

        shipment.markOutForDelivery();
        shipment = repository.save(shipment);

        shipment.failDelivery();
        shipment = repository.save(shipment);

        shipment.retryDelivery();
        shipment = repository.save(shipment);

        shipment.deliver();
        shipment = repository.save(shipment);

        assertEquals(
                ShipmentStatus.DELIVERED,
                shipment.getStatus()
        );

        assertEquals(6L, shipment.getVersion());
    }

    @Test
    void shouldAllowOnlyOneConcurrentLifecycleUpdate()
            throws Exception {

        Shipment saved = createShipment();

        Shipment first = repository.findByIdAndTenantId(
                saved.getId(), tenantId
        ).orElseThrow();

        Shipment second = repository.findByIdAndTenantId(
                saved.getId(), tenantId
        ).orElseThrow();

        first.prepareForDispatch();

        second.cancel();

        CyclicBarrier barrier = new CyclicBarrier(2);

        ExecutorService executor = Executors.newFixedThreadPool(2);

        try {

            Future<Boolean> firstResult = executor.submit(
                    () -> attemptUpdate(first, barrier)
            );

            Future<Boolean> secondResult = executor.submit(
                    () -> attemptUpdate(second, barrier)
            );

            boolean firstSucceeded =
                    firstResult.get(20, TimeUnit.SECONDS);

            boolean secondSucceeded =
                    secondResult.get(20, TimeUnit.SECONDS);

            assertNotEquals(firstSucceeded, secondSucceeded);

            Shipment persisted = repository.findByIdAndTenantId(
                    saved.getId(), tenantId
            ).orElseThrow();

            assertEquals(1L, persisted.getVersion());

            assertTrue(
                    persisted.getStatus()
                            == ShipmentStatus.READY_FOR_DISPATCH
                    || persisted.getStatus()
                            == ShipmentStatus.CANCELLED
            );

        } finally {

            executor.shutdownNow();
        }
    }

    private boolean attemptUpdate(
            Shipment shipment,
            CyclicBarrier barrier) throws Exception {

        barrier.await(10, TimeUnit.SECONDS);

        try {

            repository.save(shipment);

            return true;

        } catch (OptimisticLockingFailureException exception) {

            return false;
        }
    }
}
