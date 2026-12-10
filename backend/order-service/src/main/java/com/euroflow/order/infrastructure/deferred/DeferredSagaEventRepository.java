package com.euroflow.order.infrastructure.deferred;

import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import com.euroflow.events.EventCodec;
import com.euroflow.events.EventEnvelope;

@Repository
@Profile("postgres")
public class DeferredSagaEventRepository {

    private final JdbcTemplate jdbc;

    private final EventCodec codec = new EventCodec();

    public DeferredSagaEventRepository(JdbcTemplate jdbc) {

        this.jdbc = jdbc;
    }

    @Transactional
    public void defer(EventEnvelope<?> event) {

        jdbc.update("""
                INSERT INTO deferred_saga_events (
                    event_id,
                    tenant_id,
                    aggregate_id,
                    event_type,
                    payload
                )
                VALUES (?, ?, ?, ?, ?)
                ON CONFLICT (event_id) DO NOTHING
                """,
                event.eventId(),
                event.tenantId(),
                event.aggregateId(),
                event.eventType().name(),
                codec.encode(event)
        );
    }
}
