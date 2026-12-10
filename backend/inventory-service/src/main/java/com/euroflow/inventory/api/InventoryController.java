package com.euroflow.inventory.api;

import com.euroflow.inventory.api.dto.CreateInventoryItemRequest;
import com.euroflow.inventory.api.dto.InventoryItemResponse;
import com.euroflow.inventory.api.dto.ReplenishInventoryRequest;

import com.euroflow.inventory.application.CreateInventoryItemCommand;
import com.euroflow.inventory.application.InventoryService;

import com.euroflow.inventory.domain.InventoryItem;

import com.euroflow.inventory.infrastructure.security.InventoryTenantResolver;

import jakarta.validation.Valid;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.PathVariable;

import java.net.URI;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/inventory")
public class InventoryController {

    private final InventoryService service;

    private final InventoryTenantResolver tenantResolver;

    public InventoryController(
            InventoryService service,
            InventoryTenantResolver tenantResolver) {

        this.service = service;
        this.tenantResolver = tenantResolver;
    }

    @PostMapping
    public ResponseEntity<InventoryItemResponse> createItem(
            @AuthenticationPrincipal Jwt jwt,

            @Valid
            @RequestBody CreateInventoryItemRequest request) {

        UUID tenantId = tenantResolver.resolveTenantId(jwt);

        InventoryItem item = service.createItem(
                new CreateInventoryItemCommand(
                        tenantId,
                        request.sku(),
                        request.initialQuantity()
                )
        );

        return ResponseEntity
                .created(
                        URI.create(
                                "/api/v1/inventory/" + item.getId()
                        )
                )
                .body(InventoryItemResponse.from(item));
    }

    @GetMapping("/{id}")
    public ResponseEntity<InventoryItemResponse> getItem(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id) {

        UUID tenantId = tenantResolver.resolveTenantId(jwt);

        return service.getItem(tenantId, id)
                .map(InventoryItemResponse::from)
                .map(ResponseEntity::ok)
                .orElseGet(
                        () -> ResponseEntity.notFound().build()
                );
    }

    @GetMapping
    public List<InventoryItemResponse> getItems(
            @AuthenticationPrincipal Jwt jwt) {

        UUID tenantId = tenantResolver.resolveTenantId(jwt);

        return service.getItems(tenantId)
                .stream()
                .map(InventoryItemResponse::from)
                .toList();
    }

    @PostMapping("/replenishments")
    public InventoryItemResponse replenish(
            @AuthenticationPrincipal Jwt jwt,

            @Valid
            @RequestBody ReplenishInventoryRequest request) {

        UUID tenantId = tenantResolver.resolveTenantId(jwt);

        InventoryItem item = service.replenish(
                tenantId,
                request.sku(),
                request.quantity()
        );

        return InventoryItemResponse.from(item);
    }
}
