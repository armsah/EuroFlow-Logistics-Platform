package com.euroflow.order.api;

import java.net.URI;
import java.util.List;
import java.util.UUID;

import org.springframework.context.annotation.Profile;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.euroflow.order.api.dto.CreateOrderRequest;
import com.euroflow.order.api.dto.OrderResponse;
import com.euroflow.order.application.CreateOrderCommand;
import com.euroflow.order.application.OrderService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1/orders")
@Profile("local")
public class OrderController {

    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @PostMapping
    public ResponseEntity<OrderResponse> createOrder(
            @RequestHeader("X-Tenant-Id") UUID tenantId,
            @Valid @RequestBody CreateOrderRequest request) {
        
        CreateOrderCommand command = new CreateOrderCommand(
            tenantId,
            request.customerReference(),
            request.sku(),
            request.quantity()
        );

        OrderResponse response =
                OrderResponse.from(orderService.createOrder(command));

        URI location = URI.create("/api/v1/orders/" + response.id());

        return ResponseEntity.created(location).body(response);

    }

    @GetMapping("/{id}")
    public ResponseEntity<OrderResponse> getOrder(
            @PathVariable UUID id,
            @RequestHeader("X-Tenant-id") UUID tenantId) {
        
        return orderService.getOrder(id, tenantId)
                .map(OrderResponse::from)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @GetMapping
    public List<OrderResponse> getOrders(
            @RequestHeader("X-Tenant-Id") UUID tenantId) {
        
        return orderService.getOrders(tenantId)
                .stream()
                .map(OrderResponse::from)
                .toList();
    }
    
}
