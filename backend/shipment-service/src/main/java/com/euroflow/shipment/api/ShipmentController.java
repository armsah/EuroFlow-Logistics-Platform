package com.euroflow.shipment.api;

import com.euroflow.shipment.api.dto.ShipmentActionRequest;
import com.euroflow.shipment.api.dto.ShipmentResponse;
import com.euroflow.shipment.application.ShipmentService;
import com.euroflow.shipment.infrastructure.security.ShipmentTenantResolver;

import jakarta.validation.Valid;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/shipments")
public class ShipmentController {

    private final ShipmentService service;

    private final ShipmentTenantResolver tenantResolver;

    public ShipmentController(
            ShipmentService service,
            ShipmentTenantResolver tenantResolver) {

        this.service = service;
        this.tenantResolver = tenantResolver;
    }

    @GetMapping
    public List<ShipmentResponse> getShipments(
            @AuthenticationPrincipal Jwt jwt) {

        UUID tenantId = tenantResolver.resolveTenantId(jwt);

        return service.getShipments(tenantId)
                .stream()
                .map(ShipmentResponse::from)
                .toList();
    }

    @GetMapping("/{id}")
    public ResponseEntity<ShipmentResponse> getShipment(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id) {

        UUID tenantId = tenantResolver.resolveTenantId(jwt);

        return service.getShipment(tenantId, id)
                .map(ShipmentResponse::from)
                .map(ResponseEntity::ok)
                .orElseGet(() ->
                        ResponseEntity.notFound().build()
                );
    }

    @GetMapping("/orders/{orderId}")
    public ResponseEntity<ShipmentResponse> getShipmentByOrder(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID orderId) {

        UUID tenantId = tenantResolver.resolveTenantId(jwt);

        return service.getShipmentByOrder(tenantId, orderId)
                .map(ShipmentResponse::from)
                .map(ResponseEntity::ok)
                .orElseGet(() ->
                        ResponseEntity.notFound().build()
                );
    }

    @GetMapping("/tracking")
    public ResponseEntity<ShipmentResponse> getShipmentByTrackingNumber(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam String trackingNumber) {

        UUID tenantId = tenantResolver.resolveTenantId(jwt);

        return service.getShipmentByTrackingNumber(
                        tenantId,
                        trackingNumber
                )
                .map(ShipmentResponse::from)
                .map(ResponseEntity::ok)
                .orElseGet(() ->
                        ResponseEntity.notFound().build()
                );
    }

    @PostMapping("/{id}/actions")
    public ShipmentResponse executeAction(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @Valid @RequestBody ShipmentActionRequest request) {

        UUID tenantId = tenantResolver.resolveTenantId(jwt);

        return ShipmentResponse.from(
                service.executeAction(
                        tenantId,
                        id,
                        request.action()
                )
        );
    }
}