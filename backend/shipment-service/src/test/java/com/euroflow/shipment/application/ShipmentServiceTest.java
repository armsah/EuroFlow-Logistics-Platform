package com.euroflow.shipment.application;

import com.euroflow.shipment.domain.Shipment;
import com.euroflow.shipment.domain.ShipmentRepository;
import com.euroflow.shipment.domain.ShipmentStatus;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.never;

@ExtendWith(MockitoExtension.class)
class ShipmentServiceTest {

    @Mock
    private ShipmentRepository repository;

    @InjectMocks
    private ShipmentService service;

    private UUID tenantId;
    private UUID orderId;
    private Shipment shipment;

    @BeforeEach
    void setUp() {

        tenantId = UUID.randomUUID();
        orderId = UUID.randomUUID();

        shipment = new Shipment(
                tenantId,
                orderId,
                "EF-TEST-001"
        );
    }

    @Test
    void shouldCreateShipment() {

        when(repository.findByTenantIdAndOrderId(
                tenantId, orderId
        )).thenReturn(Optional.empty());

        when(repository.save(any(Shipment.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        Shipment result = service.createShipment(
                new CreateShipmentCommand(tenantId, orderId)
        );

        assertEquals(tenantId, result.getTenantId());
        assertEquals(orderId, result.getOrderId());
        assertEquals(ShipmentStatus.CREATED, result.getStatus());
        assertTrue(result.getTrackingNumber().startsWith("EF-"));

        verify(repository).save(any(Shipment.class));
    }

    @Test
    void shouldRejectDuplicateShipment() {

        when(repository.findByTenantIdAndOrderId(
                tenantId, orderId
        )).thenReturn(Optional.of(shipment));

        assertThrows(
                DuplicateShipmentException.class,
                () -> service.createShipment(
                        new CreateShipmentCommand(tenantId, orderId)
                )
        );

        verify(repository, never()).save(any());
    }

    @Test
    void shouldRetrieveShipmentById() {

        when(repository.findByIdAndTenantId(
                shipment.getId(), tenantId
        )).thenReturn(Optional.of(shipment));

        assertEquals(
                shipment,
                service.getShipment(
                        tenantId,
                        shipment.getId()
                ).orElseThrow()
        );
    }

    @Test
    void shouldRetrieveShipmentByOrder() {

        when(repository.findByTenantIdAndOrderId(
                tenantId, orderId
        )).thenReturn(Optional.of(shipment));

        assertEquals(
                shipment,
                service.getShipmentByOrder(
                        tenantId, orderId
                ).orElseThrow()
        );
    }

    @Test
    void shouldRetrieveShipmentByTrackingNumber() {

        when(repository.findByTenantIdAndTrackingNumber(
                tenantId, shipment.getTrackingNumber()
        )).thenReturn(Optional.of(shipment));

        assertEquals(
                shipment,
                service.getShipmentByTrackingNumber(
                        tenantId,
                        shipment.getTrackingNumber()
                ).orElseThrow()
        );
    }

    @Test
    void shouldListTenantShipments() {

        when(repository.findAllByTenantId(tenantId))
                .thenReturn(List.of(shipment));

        assertEquals(
                List.of(shipment),
                service.getShipments(tenantId)
        );
    }

    @Test
    void shouldRejectCrossTenantLookup() {

        UUID otherTenant = UUID.randomUUID();

        when(repository.findByIdAndTenantId(
                shipment.getId(), otherTenant
        )).thenReturn(Optional.empty());

        assertTrue(
                service.getShipment(
                        otherTenant,
                        shipment.getId()
                ).isEmpty()
        );
    }

    @ParameterizedTest
    @CsvSource({
            "CREATED,PREPARE,READY_FOR_DISPATCH",
            "READY_FOR_DISPATCH,DISPATCH,IN_TRANSIT",
            "IN_TRANSIT,OUT_FOR_DELIVERY,OUT_FOR_DELIVERY",
            "OUT_FOR_DELIVERY,DELIVER,DELIVERED",
            "OUT_FOR_DELIVERY,FAIL_DELIVERY,DELIVERY_FAILED",
            "DELIVERY_FAILED,RETRY_DELIVERY,OUT_FOR_DELIVERY",
            "CREATED,CANCEL,CANCELLED",
            "READY_FOR_DISPATCH,CANCEL,CANCELLED"
    })
    void shouldExecuteValidLifecycleAction(
            ShipmentStatus initialStatus,
            ShipmentAction action,
            ShipmentStatus expectedStatus) {

        Shipment existing = Shipment.rehydrate(
                shipment.getId(),
                tenantId,
                orderId,
                shipment.getTrackingNumber(),
                initialStatus,
                Instant.now(),
                0L
        );

        when(repository.findByIdAndTenantId(
                existing.getId(), tenantId
        )).thenReturn(Optional.of(existing));

        when(repository.save(existing)).thenReturn(existing);

        Shipment result = service.executeAction(
                tenantId,
                existing.getId(),
                action
        );

        assertEquals(expectedStatus, result.getStatus());

        verify(repository).save(existing);
    }

    @Test
    void shouldRejectInvalidLifecycleAction() {

        when(repository.findByIdAndTenantId(
                shipment.getId(), tenantId
        )).thenReturn(Optional.of(shipment));

        assertThrows(
                IllegalStateException.class,
                () -> service.executeAction(
                        tenantId,
                        shipment.getId(),
                        ShipmentAction.DELIVER
                )
        );

        verify(repository, never()).save(any());
    }

    @Test
    void shouldRejectActionForMissingShipment() {

        when(repository.findByIdAndTenantId(
                shipment.getId(), tenantId
        )).thenReturn(Optional.empty());

        assertThrows(
                ShipmentNotFoundException.class,
                () -> service.executeAction(
                        tenantId,
                        shipment.getId(),
                        ShipmentAction.PREPARE
                )
        );

        verify(repository, never()).save(any());
    }
}
