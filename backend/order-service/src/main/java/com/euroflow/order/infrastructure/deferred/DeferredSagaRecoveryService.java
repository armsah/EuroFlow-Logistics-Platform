package com.euroflow.order.infrastructure.deferred;

import java.util.UUID;

import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Profile("postgres")
public class DeferredSagaRecoveryService {

    private final JdbcTemplate jdbc;

    public DeferredSagaRecoveryService(JdbcTemplate jdbc) {

        this.jdbc = jdbc;
    }

    @Transactional
    public boolean requeue(
            UUID tenantId,
            UUID eventId) {

        if (tenantId == null || eventId == null) {

            throw new IllegalArgumentException(
                    "Tenant and event identifiers are required");
        }

        return jdbc.update("""
                UPDATE deferred_saga_events
                SET status = 'PENDING',
                    attempts = 0,
                    next_attempt_at = NOW(),
                    last_error = NULL
                WHERE tenant_id = ?
                  AND event_id = ?
                  AND status = 'FAILED'
                """,
                tenantId,
                eventId
        ) == 1;
    }
}
