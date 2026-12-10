package com.euroflow.events;

import io.opentelemetry.api.GlobalOpenTelemetry;
import io.opentelemetry.api.trace.Span;
import io.opentelemetry.api.trace.SpanKind;
import io.opentelemetry.api.trace.StatusCode;
import io.opentelemetry.api.trace.propagation.W3CTraceContextPropagator;
import io.opentelemetry.context.Context;
import io.opentelemetry.context.Scope;
import io.opentelemetry.context.propagation.TextMapGetter;

import java.util.Map;
import java.util.Objects;

public final class ConsumerTracing {

    private static final TextMapGetter<Map<String, String>> GETTER =
            new TextMapGetter<>() {

                @Override
                public Iterable<String> keys(Map<String, String> carrier) {
                    return carrier.keySet();
                }

                @Override
                public String get(
                        Map<String, String> carrier,
                        String key) {

                    return carrier == null ? null : carrier.get(key);
                }
            };

    private ConsumerTracing() {
    }

    public static void process(
            String topic,
            Map<String, String> headers,
            Runnable operation) {

        Objects.requireNonNull(topic);
        Objects.requireNonNull(headers);
        Objects.requireNonNull(operation);

        Context parent = W3CTraceContextPropagator.getInstance()
                .extract(Context.root(), headers, GETTER);

        Span span = GlobalOpenTelemetry
                .getTracer("com.euroflow.messaging")
                .spanBuilder(topic + " process")
                .setParent(parent)
                .setSpanKind(SpanKind.CONSUMER)
                .setAttribute("messaging.system", "kafka")
                .setAttribute("messaging.destination.name", topic)
                .setAttribute("messaging.operation.name", "process")
                .setAttribute("messaging.operation.type", "process")
                .startSpan();

        try (Scope ignored = span.makeCurrent()) {
            operation.run();

        } catch (RuntimeException | Error exception) {
            span.setStatus(StatusCode.ERROR);
            span.setAttribute(
                    "error.type",
                    exception.getClass().getName()
            );
            throw exception;

        } finally {
            span.end();
        }
    }
}
