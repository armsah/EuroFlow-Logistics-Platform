package com.euroflow.inventory.infrastructure.persistence;

import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.euroflow.inventory.domain.InventoryReservation;

@Repository
@Transactional(propagation = Propagation.MANDATORY)
public class ReservationRepository {

    private final JdbcTemplate jdbcTemplate;

    public ReservationRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public boolean claimOrder(
            UUID tenantId,
            UUID orderId,
            UUID eventId) {

        return jdbcTemplate.update("""
                INSERT INTO inventory_order_decisions (
                    tenant_id,
                    order_id,
                    source_event_id
                )
                VALUES (?, ?, ?)
                ON CONFLICT (tenant_id, order_id) DO NOTHING
                """,
                tenantId,
                orderId,
                eventId
        ) == 1;
    }

    public void save(InventoryReservation reservation) {

        jdbcTemplate.update("""
                INSERT INTO inventory_reservations (
                    id,
                    tenant_id,
                    order_id,
                    inventory_item_id,
                    sku,
                    quantity
                )
                VALUES (?, ?, ?, ?, ?, ?)
                """,
                reservation.id(),
                reservation.tenantId(),
                reservation.orderId(),
                reservation.inventoryItemId(),
                reservation.sku(),
                reservation.quantity()
        );
    }
}
