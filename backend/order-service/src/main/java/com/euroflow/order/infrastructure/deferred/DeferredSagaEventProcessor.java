package com.euroflow.order.infrastructure.deferred;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import com.euroflow.events.EventCodec;
import com.euroflow.order.application.OrderLifecycleService;
import com.euroflow.order.application.SagaPrerequisiteException;

@Service
@Profile("postgres")
public class DeferredSagaEventProcessor {

    private static final Logger log =
            LoggerFactory.getLogger(
                    DeferredSagaEventProcessor.class);

    private final JdbcTemplate jdbc;
    private final OrderLifecycleService lifecycle;

    private final TransactionTemplate transaction;
    private final TransactionTemplate eventTransaction;

    private final EventCodec codec = new EventCodec();

    private final int maxAttempts;

    public DeferredSagaEventProcessor(
            JdbcTemplate jdbc,
            OrderLifecycleService lifecycle,
            PlatformTransactionManager transactionManager,

            @Value("${euroflow.deferred.max-attempts:30}")
            int maxAttempts) {

        if (maxAttempts < 1) {
            throw new IllegalArgumentException(
                    "Maximum deferred attempts must be positive");
        }

        this.jdbc = jdbc;
        this.lifecycle = lifecycle;
        this.maxAttempts = maxAttempts;

        this.transaction =
                new TransactionTemplate(transactionManager);

        this.eventTransaction =
                new TransactionTemplate(transactionManager);

        this.eventTransaction.setPropagationBehavior(
                TransactionDefinition.PROPAGATION_REQUIRES_NEW
        );
    }

    public boolean processNext() {

        return Boolean.TRUE.equals(
                transaction.execute(status -> {

                    var rows = jdbc.query("""
                            SELECT event_id,
                                   payload,
                                   attempts
                            FROM deferred_saga_events
                            WHERE status = 'PENDING'
                              AND next_attempt_at <= NOW()
                            ORDER BY created_at, event_id
                            LIMIT 1
                            FOR UPDATE SKIP LOCKED
                            """,
                            (rs, rowNumber) ->
                                    new DeferredEvent(
                                            rs.getObject(
                                                    "event_id",
                                                    UUID.class),
                                            rs.getString("payload"),
                                            rs.getInt("attempts")
                                    )
                    );

                    if (rows.isEmpty()) {
                        return false;
                    }

                    var row = rows.getFirst();

                    try {

                        var event = codec.decode(row.payload());

                        if (!row.eventId().equals(
                                event.eventId())) {

                            throw new IllegalArgumentException(
                                    "Deferred event identity mismatch");
                        }

                        eventTransaction.executeWithoutResult(
                                ignored -> lifecycle.process(event)
                        );

                    } catch (SagaPrerequisiteException exception) {

                        recordFailure(row, exception, false);
                        return true;

                    } catch (IllegalArgumentException exception) {

                        recordFailure(row, exception, true);
                        return true;

                    } catch (RuntimeException exception) {

                        recordFailure(row, exception, false);
                        return true;
                    }

                    jdbc.update("""
                            UPDATE deferred_saga_events
                            SET status = 'PROCESSED',
                                attempts = attempts + 1,
                                processed_at = NOW(),
                                last_error = NULL
                            WHERE event_id = ?
                            """,
                            row.eventId()
                    );

                    log.info(
                            "Deferred saga event processed: {}",
                            row.eventId()
                    );

                    return true;
                })
        );
    }

    private void recordFailure(
            DeferredEvent event,
            RuntimeException exception,
            boolean permanent) {

        int attempts = event.attempts() + 1;

        String status =
                permanent || attempts >= maxAttempts
                        ? "FAILED"
                        : "PENDING";

        long delay = Math.min(
                300L,
                1L << Math.min(attempts, 8)
        );

        jdbc.update("""
                UPDATE deferred_saga_events
                SET status = ?,
                    attempts = ?,
                    next_attempt_at = ?,
                    last_error = ?
                WHERE event_id = ?
                """,
                status,
                attempts,
                Timestamp.from(
                        Instant.now().plusSeconds(delay)),
                exception.getClass().getSimpleName(),
                event.eventId()
        );

        log.warn(
                "Deferred event processing unsuccessful: eventId={}, attempts={}, status={}, error={}",
                event.eventId(),
                attempts,
                status,
                exception.getClass().getSimpleName()
        );
    }

    private record DeferredEvent(
            UUID eventId,
            String payload,
            int attempts) {
    }
}
