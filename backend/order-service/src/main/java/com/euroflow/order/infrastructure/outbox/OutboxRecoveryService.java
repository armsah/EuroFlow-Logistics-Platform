package com.euroflow.order.infrastructure.outbox;

import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import org.springframework.context.annotation.Profile;

@Service
@Profile("postgres")
public class OutboxRecoveryService {

    private final JdbcTemplate jdbc;

    public OutboxRecoveryService(JdbcTemplate jdbc) {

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
                UPDATE outbox_events
                SET status = 'PENDING',
                    attempts = 0,
                    next_attempt_at = NOW(),
                    last_error = NULL
                WHERE event_id = ?
                  AND tenant_id = ?
                  AND status = 'FAILED'
                """,
                eventId,
                tenantId
        ) == 1;
    }
}
