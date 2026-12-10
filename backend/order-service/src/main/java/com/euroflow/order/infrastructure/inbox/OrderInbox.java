package com.euroflow.order.infrastructure.inbox;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.euroflow.events.EventEnvelope;

@Repository
@org.springframework.context.annotation.Profile("postgres")
public class OrderInbox {

    private final JdbcTemplate jdbcTemplate;

    public OrderInbox(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public boolean claim(EventEnvelope<?> event) {

        return jdbcTemplate.update("""
                INSERT INTO inbox_events (
                    event_id,
                    tenant_id,
                    aggregate_id,
                    event_type
                )
                VALUES (?, ?, ?, ?)
                ON CONFLICT (event_id) DO NOTHING
                """,
                event.eventId(),
                event.tenantId(),
                event.aggregateId(),
                event.eventType().name()
        ) == 1;
    }
}
