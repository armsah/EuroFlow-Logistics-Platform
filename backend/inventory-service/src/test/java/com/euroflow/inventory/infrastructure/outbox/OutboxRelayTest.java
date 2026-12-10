package com.euroflow.inventory.infrastructure.outbox;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

class OutboxRelayTest {

    private OutboxProcessor processor;

    @BeforeEach
    void setUp() {
        processor = mock(OutboxProcessor.class);
    }

    @Test
    void rejectsInvalidBatchSize() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new OutboxRelay(processor, 0)
        );
    }

    @Test
    void stopsImmediatelyWhenQueueIsEmpty() {
        when(processor.processNext()).thenReturn(false);

        new OutboxRelay(processor, 20).publishPendingEvents();

        verify(processor).processNext();
        verifyNoMoreInteractions(processor);
    }

    @Test
    void processesUpToConfiguredBatchSize() {
        when(processor.processNext()).thenReturn(true);

        new OutboxRelay(processor, 3).publishPendingEvents();

        verify(processor, times(3)).processNext();
        verifyNoMoreInteractions(processor);
    }

    @Test
    void stopsBeforeBatchLimitWhenQueueBecomesEmpty() {
        when(processor.processNext())
                .thenReturn(true, true, false);

        new OutboxRelay(processor, 20).publishPendingEvents();

        verify(processor, times(3)).processNext();
        verifyNoMoreInteractions(processor);
    }
}
