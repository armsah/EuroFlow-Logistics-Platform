package com.euroflow.events;

import io.opentelemetry.api.trace.Span;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ConsumerTracingTest {

    @Test
    void processesMessageWithoutTraceHeaders() {
        AtomicInteger calls = new AtomicInteger();

        ConsumerTracing.process(
                "euroflow.order.created.v1",
                Map.of(),
                calls::incrementAndGet
        );

        assertEquals(1, calls.get());
    }

    @Test
    void processesMessageWithValidTraceparent() {
        AtomicInteger calls = new AtomicInteger();

        ConsumerTracing.process(
                "euroflow.order.created.v1",
                Map.of(
                        "traceparent",
                        "00-0123456789abcdef0123456789abcdef-0123456789abcdef-01"
                ),
                calls::incrementAndGet
        );

        assertEquals(1, calls.get());
    }

    @Test
    void processesMessageWithMalformedTraceparent() {
        AtomicInteger calls = new AtomicInteger();

        ConsumerTracing.process(
                "euroflow.order.created.v1",
                Map.of("traceparent", "invalid"),
                calls::incrementAndGet
        );

        assertEquals(1, calls.get());
    }

    @Test
    void preservesOriginalProcessingException() {
        var failure = new IllegalStateException("Processing failed");

        var actual = assertThrows(
                IllegalStateException.class,
                () -> ConsumerTracing.process(
                        "euroflow.order.created.v1",
                        Map.of(),
                        () -> {
                            throw failure;
                        }
                )
        );

        assertSame(failure, actual);
    }

    @Test
    void restoresPreviousTracingContext() {
        var previous = Span.current().getSpanContext();

        ConsumerTracing.process(
                "euroflow.order.created.v1",
                Map.of(),
                () -> {}
        );

        assertEquals(previous, Span.current().getSpanContext());
    }

    @Test
    void restoresContextAfterProcessingFailure() {
        var previous = Span.current().getSpanContext();

        assertThrows(
                IllegalStateException.class,
                () -> ConsumerTracing.process(
                        "euroflow.order.created.v1",
                        Map.of(),
                        () -> {
                            throw new IllegalStateException();
                        }
                )
        );

        assertEquals(previous, Span.current().getSpanContext());
    }
}
