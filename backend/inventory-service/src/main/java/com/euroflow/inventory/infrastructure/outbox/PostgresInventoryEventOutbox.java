package com.euroflow.inventory.infrastructure.outbox;

import java.sql.Timestamp;

import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.euroflow.events.EventCodec;
import com.euroflow.events.EventEnvelope;
import com.euroflow.inventory.application.InventoryEventOutbox;

@Repository

public class PostgresInventoryEventOutbox
        implements InventoryEventOutbox {

    private final JdbcTemplate jdbcTemplate;
    private final EventCodec codec = new EventCodec();

    public PostgresInventoryEventOutbox(
            JdbcTemplate jdbcTemplate) {

        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void append(EventEnvelope<?> event) {

        jdbcTemplate.update("""
                INSERT INTO outbox_events (
                    event_id,
                    tenant_id,
                    aggregate_id,
                    event_type,
                    topic,
                    partition_key,
                    payload,
                    created_at
                )
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """,

                event.eventId(),
                event.tenantId(),
                event.aggregateId(),
                event.eventType().name(),
                event.eventType().getTopic(),
                event.partitionKey(),
                codec.encode(event),
                Timestamp.from(event.occurredAt())
        );
    }
}