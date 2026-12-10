package com.euroflow.order.api;

import java.net.URI;
import java.util.List;
import java.util.UUID;

import org.springframework.context.annotation.Profile;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.euroflow.order.api.dto.CreateOrderRequest;
import com.euroflow.order.api.dto.OrderResponse;
import com.euroflow.order.application.CreateOrderCommand;
import com.euroflow.order.application.OrderService;
import com.euroflow.order.infrastructure.security.JwtTenantResolver;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1/orders")
@Profile("!local & !test")
public class AuthenticatedOrderController {

    private final OrderService orderService;
    private final JwtTenantResolver tenantResolver;

    public AuthenticatedOrderController(
            OrderService orderService,
            JwtTenantResolver tenantResolver) {

        this.orderService = orderService;
        this.tenantResolver = tenantResolver;
    }

    @PostMapping
    public ResponseEntity<OrderResponse> createOrder(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody CreateOrderRequest request) {

        UUID tenantId = tenantResolver.resolveTenantId(jwt);

        CreateOrderCommand command = new CreateOrderCommand(
                tenantId,
                request.customerReference(),
                request.sku(),
                request.quantity()
        );

        OrderResponse response = OrderResponse.from(
                orderService.createOrder(command)
        );

        URI location = URI.create(
                "/api/v1/orders/" + response.id()
        );

        return ResponseEntity.created(location).body(response);
    }

    @GetMapping("/{id}")
    public ResponseEntity<OrderResponse> getOrder(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id) {

        UUID tenantId = tenantResolver.resolveTenantId(jwt);

        return orderService.getOrder(id, tenantId)
                .map(OrderResponse::from)
                .map(ResponseEntity::ok)
                .orElseGet(
                        () -> ResponseEntity.notFound().build()
                );
    }

    @GetMapping
    public List<OrderResponse> getOrders(
            @AuthenticationPrincipal Jwt jwt) {

        UUID tenantId = tenantResolver.resolveTenantId(jwt);

        return orderService.getOrders(tenantId)
                .stream()
                .map(OrderResponse::from)
                .toList();
    }
}
