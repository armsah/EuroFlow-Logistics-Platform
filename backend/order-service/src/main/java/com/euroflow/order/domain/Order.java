package com.euroflow.order.domain;

import java.time.Instant;
import java.util.UUID;

public class Order {

    private final UUID id;
    private final UUID tenantId;
    private final String customerReference;
    private final Instant createdAt;

    public Order(UUID tenantId, String customerReference) {

        if (tenantId == null) {
            throw new IllegalArgumentException("Tenant ID is required");
        }

        if (customerReference == null || customerReference.isBlank()) {
            throw new IllegalArgumentException("Customer reference is required");
        }

        this.id = UUID.randomUUID();
        this.tenantId = tenantId;
        this.customerReference = customerReference;
        this.createdAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public UUID getTenantId() {
        return tenantId;
    }

    public String getCustomerReference() {
        return customerReference;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}