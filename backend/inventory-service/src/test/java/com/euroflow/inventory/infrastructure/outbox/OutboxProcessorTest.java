package com.euroflow.inventory.infrastructure.outbox;

import java.sql.Timestamp;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import com.euroflow.inventory.infrastructure.messaging.KafkaEventPublisher;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class OutboxProcessorTest {

    private JdbcTemplate jdbcTemplate;
    private KafkaEventPublisher publisher;
    private OutboxProcessor processor;

    @BeforeEach
    void setUp() {
        jdbcTemplate = mock(JdbcTemplate.class);
        publisher = mock(KafkaEventPublisher.class);
        processor = new OutboxProcessor(jdbcTemplate, publisher, 3);
    }

    @Test
    void rejectsInvalidMaximumAttempts() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new OutboxProcessor(jdbcTemplate, publisher, 0)
        );
    }

    @Test
    void returnsFalseWhenNoPendingEventsExist() {
        stubMessages(List.of());

        assertFalse(processor.processNext());

        verifyNoInteractions(publisher);
    }

    @Test
    void malformedPayloadSchedulesRetry() {
        UUID eventId = UUID.randomUUID();

        stubMessages(List.of(new OutboxMessage(
                eventId,
                "euroflow.order.created.v1",
                "invalid-key",
                "{invalid-json",
                0
        )));

        assertTrue(processor.processNext());

        verify(jdbcTemplate).update(
                anyString(),
                eq("PENDING"),
                eq(1),
                any(Timestamp.class),
                anyString(),
                eq(eventId)
        );

        verifyNoInteractions(publisher);
    }

    @Test
    void exhaustedAttemptsMarkEventFailed() {
        UUID eventId = UUID.randomUUID();

        stubMessages(List.of(new OutboxMessage(
                eventId,
                "euroflow.order.created.v1",
                "invalid-key",
                "{invalid-json",
                2
        )));

        assertTrue(processor.processNext());

        verify(jdbcTemplate).update(
                anyString(),
                eq("FAILED"),
                eq(3),
                any(Timestamp.class),
                anyString(),
                eq(eventId)
        );

        verifyNoInteractions(publisher);
    }

    @SuppressWarnings("unchecked")
    private void stubMessages(List<OutboxMessage> messages) {
        when(jdbcTemplate.query(
                anyString(),
                any(RowMapper.class)
        )).thenReturn(messages);
    }
}
