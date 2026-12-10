package com.euroflow.inventory.application;

import com.euroflow.inventory.domain.InventoryItem;
import com.euroflow.inventory.domain.InventoryRepository;
import com.euroflow.inventory.domain.InsufficientStockException;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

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
class InventoryServiceTest {

    @Mock
    private InventoryRepository repository;

    private InventoryService service;
    private UUID tenantId;
    private InventoryItem item;

    @BeforeEach
    void setUp() {

        service = new InventoryService(repository);

        tenantId = UUID.randomUUID();

        item = new InventoryItem(
                tenantId,
                "SKU-001",
                100
        );
    }

    @Test
    void shouldCreateInventoryItem() {

        when(repository.findByTenantIdAndSku(
                tenantId, "SKU-001"
        )).thenReturn(Optional.empty());

        when(repository.save(any(InventoryItem.class)))
                .thenAnswer(invocation ->
                        invocation.getArgument(0));

        InventoryItem result = service.createItem(
                new CreateInventoryItemCommand(
                        tenantId,
                        "SKU-001",
                        100
                )
        );

        assertEquals(tenantId, result.getTenantId());
        assertEquals("SKU-001", result.getSku());
        assertEquals(100, result.getAvailableQuantity());

        verify(repository).save(any(InventoryItem.class));
    }

    @Test
    void shouldRejectDuplicateSkuWithinTenant() {

        when(repository.findByTenantIdAndSku(
                tenantId, "SKU-001"
        )).thenReturn(Optional.of(item));

        assertThrows(
                DuplicateInventoryItemException.class,
                () -> service.createItem(
                        new CreateInventoryItemCommand(
                                tenantId,
                                "SKU-001",
                                100
                        )
                )
        );

        verify(repository, never())
                .save(any(InventoryItem.class));
    }

    @Test
    void shouldRetrieveInventoryById() {

        when(repository.findByIdAndTenantId(
                item.getId(), tenantId
        )).thenReturn(Optional.of(item));

        assertEquals(
                item,
                service.getItem(
                        tenantId,
                        item.getId()
                ).orElseThrow()
        );
    }

    @Test
    void shouldRetrieveInventoryBySku() {

        mockExistingItem();

        assertEquals(
                item,
                service.getItemBySku(
                        tenantId,
                        "SKU-001"
                ).orElseThrow()
        );
    }

    @Test
    void shouldListTenantInventory() {

        when(repository.findAllByTenantId(tenantId))
                .thenReturn(List.of(item));

        assertEquals(
                List.of(item),
                service.getItems(tenantId)
        );

        verify(repository).findAllByTenantId(tenantId);
    }

    @Test
    void shouldNotRetrieveAnotherTenantInventory() {

        UUID otherTenant = UUID.randomUUID();

        when(repository.findByIdAndTenantId(
                item.getId(), otherTenant
        )).thenReturn(Optional.empty());

        assertTrue(
                service.getItem(
                        otherTenant,
                        item.getId()
                ).isEmpty()
        );
    }

    @Test
    void shouldReserveStock() {

        mockExistingItem();

        when(repository.save(item)).thenReturn(item);

        InventoryItem result = service.reserve(
                tenantId,
                "SKU-001",
                30
        );

        assertEquals(30, result.getReservedQuantity());
        assertEquals(70, result.getAvailableQuantity());

        verify(repository).save(item);
    }

    @Test
    void shouldRejectInsufficientStock() {

        mockExistingItem();

        assertThrows(
                InsufficientStockException.class,
                () -> service.reserve(
                        tenantId,
                        "SKU-001",
                        101
                )
        );

        verify(repository, never())
                .save(any(InventoryItem.class));
    }

    @Test
    void shouldReleaseStock() {

        item.reserve(40);

        mockExistingItem();

        when(repository.save(item)).thenReturn(item);

        InventoryItem result = service.release(
                tenantId,
                "SKU-001",
                20
        );

        assertEquals(20, result.getReservedQuantity());
        assertEquals(80, result.getAvailableQuantity());
    }

    @Test
    void shouldReplenishStock() {

        mockExistingItem();

        when(repository.save(item)).thenReturn(item);

        InventoryItem result = service.replenish(
                tenantId,
                "SKU-001",
                50
        );

        assertEquals(150, result.getTotalQuantity());
    }

    @Test
    void shouldConsumeReservedStock() {

        item.reserve(40);

        mockExistingItem();

        when(repository.save(item)).thenReturn(item);

        InventoryItem result = service.consumeReserved(
                tenantId,
                "SKU-001",
                30
        );

        assertEquals(70, result.getTotalQuantity());
        assertEquals(10, result.getReservedQuantity());
        assertEquals(60, result.getAvailableQuantity());
    }

    @Test
    void shouldRejectReservationForMissingInventory() {

        when(repository.findByTenantIdAndSku(
                tenantId, "SKU-MISSING"
        )).thenReturn(Optional.empty());

        assertThrows(
                InventoryItemNotFoundException.class,
                () -> service.reserve(
                        tenantId,
                        "SKU-MISSING",
                        10
                )
        );

        verify(repository, never())
                .save(any(InventoryItem.class));
    }

    private void mockExistingItem() {

        when(repository.findByTenantIdAndSku(
                tenantId, "SKU-001"
        )).thenReturn(Optional.of(item));
    }
}
