package com.euroflow.shipment.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public class Shipment {

    public static final int MAX_TRACKING_NUMBER_LENGTH = 100;

    private final UUID id;

    private final UUID tenantId;

    private final UUID orderId;

    private final String trackingNumber;

    private final Instant createdAt;

    private final Long version;

    private ShipmentStatus status;

    public Shipment(
            UUID tenantId,
            UUID orderId,
            String trackingNumber) {

        this(
                UUID.randomUUID(),
                tenantId,
                orderId,
                trackingNumber,
                ShipmentStatus.CREATED,
                Instant.now(),
                null
        );
    }

    private Shipment(
            UUID id,
            UUID tenantId,
            UUID orderId,
            String trackingNumber,
            ShipmentStatus status,
            Instant createdAt,
            Long version) {

        if (tenantId == null) {

            throw new IllegalArgumentException(
                    "Tenant ID is required"
            );
        }

        if (orderId == null) {

            throw new IllegalArgumentException(
                    "Order ID is required"
            );
        }

        if (trackingNumber == null
                || trackingNumber.isBlank()) {

            throw new IllegalArgumentException(
                    "Tracking number is required"
            );
        }

        if (trackingNumber.length()
                > MAX_TRACKING_NUMBER_LENGTH) {

            throw new IllegalArgumentException(
                    "Tracking number must not exceed "
                            + MAX_TRACKING_NUMBER_LENGTH
                            + " characters"
            );
        }

        if (version != null && version < 0) {

            throw new IllegalArgumentException(
                    "Version cannot be negative"
            );
        }

        this.id = Objects.requireNonNull(id);

        this.tenantId = tenantId;

        this.orderId = orderId;

        this.trackingNumber = trackingNumber;

        this.status = Objects.requireNonNull(status);

        this.createdAt = Objects.requireNonNull(createdAt);

        this.version = version;
    }

    public static Shipment rehydrate(
            UUID id,
            UUID tenantId,
            UUID orderId,
            String trackingNumber,
            ShipmentStatus status,
            Instant createdAt,
            Long version) {

        return new Shipment(
                id,
                tenantId,
                orderId,
                trackingNumber,
                status,
                createdAt,
                Objects.requireNonNull(version)
        );
    }

    public void prepareForDispatch() {

        transitionTo(
                ShipmentStatus.CREATED,
                ShipmentStatus.READY_FOR_DISPATCH
        );
    }

    public void dispatch() {

        transitionTo(
                ShipmentStatus.READY_FOR_DISPATCH,
                ShipmentStatus.IN_TRANSIT
        );
    }

    public void markOutForDelivery() {

        transitionTo(
                ShipmentStatus.IN_TRANSIT,
                ShipmentStatus.OUT_FOR_DELIVERY
        );
    }

    public void deliver() {

        transitionTo(
                ShipmentStatus.OUT_FOR_DELIVERY,
                ShipmentStatus.DELIVERED
        );
    }

    public void failDelivery() {

        transitionTo(
                ShipmentStatus.OUT_FOR_DELIVERY,
                ShipmentStatus.DELIVERY_FAILED
        );
    }

    public void retryDelivery() {

        transitionTo(
                ShipmentStatus.DELIVERY_FAILED,
                ShipmentStatus.OUT_FOR_DELIVERY
        );
    }

    public void cancel() {

        if (status != ShipmentStatus.CREATED
                && status != ShipmentStatus.READY_FOR_DISPATCH) {

            throw new IllegalStateException(
                    "Cannot cancel shipment in status " + status
            );
        }

        status = ShipmentStatus.CANCELLED;
    }

    private void transitionTo(
            ShipmentStatus expected,
            ShipmentStatus next) {

        if (status != expected) {

            throw new IllegalStateException(
                    "Cannot transition shipment from "
                            + status
                            + " to "
                            + next
            );
        }

        status = next;
    }

    public UUID getId() {
        return id;
    }

    public UUID getTenantId() {
        return tenantId;
    }

    public UUID getOrderId() {
        return orderId;
    }

    public String getTrackingNumber() {
        return trackingNumber;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public ShipmentStatus getStatus() {
        return status;
    }

    public Long getVersion() {
        return version;
    }
}
