package com.euroflow.order.infrastructure.outbox;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.euroflow.events.EventCodec;
import com.euroflow.order.infrastructure.messaging.KafkaEventPublisher;

@Service
@Profile("postgres")
@ConditionalOnProperty(
        prefix = "euroflow.messaging",
        name = "enabled",
        havingValue = "true"
)
public class OutboxProcessor {

    private static final Logger log =
            LoggerFactory.getLogger(OutboxProcessor.class);

    private final JdbcTemplate jdbcTemplate;
    private final KafkaEventPublisher publisher;
    private final EventCodec codec = new EventCodec();

    private final int maxAttempts;

    public OutboxProcessor(
            JdbcTemplate jdbcTemplate,
            KafkaEventPublisher publisher,

            @Value("${euroflow.outbox.max-attempts:10}")
            int maxAttempts) {

        if (maxAttempts < 1) {
            throw new IllegalArgumentException(
                    "Outbox maximum attempts must be positive");
        }

        this.jdbcTemplate = jdbcTemplate;
        this.publisher = publisher;
        this.maxAttempts = maxAttempts;
    }

    @Transactional
    public boolean processNext() {

        var messages = jdbcTemplate.query("""
                SELECT
                    event_id,
                    topic,
                    partition_key,
                    payload,
                    attempts
                FROM outbox_events
                WHERE status = 'PENDING'
                  AND next_attempt_at <= NOW()
                ORDER BY created_at, event_id
                LIMIT 1
                FOR UPDATE SKIP LOCKED
                """,

                (rs, rowNum) -> new OutboxMessage(
                        rs.getObject("event_id", UUID.class),
                        rs.getString("topic"),
                        rs.getString("partition_key"),
                        rs.getString("payload"),
                        rs.getInt("attempts")
                )
        );

        if (messages.isEmpty()) {
            return false;
        }

        OutboxMessage message = messages.getFirst();

        try {

            var event = codec.decode(
                    message.topic(),
                    message.partitionKey(),
                    message.payload()
            );

            if (!message.eventId().equals(event.eventId())) {
                throw new IllegalStateException(
                        "Outbox event identity mismatch");
            }

            publisher.publish(event)
                    .get(15, TimeUnit.SECONDS);

        } catch (InterruptedException exception) {

            Thread.currentThread().interrupt();

            recordFailure(message, exception);

            return false;

        } catch (Exception exception) {

            recordFailure(message, exception);

            return true;
        }

        jdbcTemplate.update("""
                UPDATE outbox_events
                SET status = 'PUBLISHED',
                    attempts = attempts + 1,
                    published_at = NOW(),
                    last_error = NULL
                WHERE event_id = ?
                """,
                message.eventId()
        );

        log.info(
                "Outbox event published: eventId={}",
                message.eventId()
        );

        return true;
    }

    private void recordFailure(
            OutboxMessage message,
            Exception exception) {

        int attempts = message.attempts() + 1;

        String status = attempts >= maxAttempts
                ? "FAILED"
                : "PENDING";

        long delaySeconds = Math.min(
                300L,
                1L << Math.min(attempts, 8)
        );

        Instant nextAttempt =
                Instant.now().plusSeconds(delaySeconds);

        jdbcTemplate.update("""
                UPDATE outbox_events
                SET status = ?,
                    attempts = ?,
                    next_attempt_at = ?,
                    last_error = ?
                WHERE event_id = ?
                """,

                status,
                attempts,
                Timestamp.from(nextAttempt),
                exception.getClass().getSimpleName(),
                message.eventId()
        );

        log.warn(
                "Outbox publishing failed: eventId={}, attempts={}, status={}",
                message.eventId(),
                attempts,
                status
        );
    }
}
