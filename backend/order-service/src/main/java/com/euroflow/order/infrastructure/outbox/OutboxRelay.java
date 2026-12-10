package com.euroflow.order.infrastructure.outbox;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@Profile("postgres")
@ConditionalOnProperty(
        prefix = "euroflow.messaging",
        name = "enabled",
        havingValue = "true"
)
public class OutboxRelay {

    private final OutboxProcessor processor;
    private final int batchSize;

    public OutboxRelay(
            OutboxProcessor processor,

            @Value("${euroflow.outbox.batch-size:20}")
            int batchSize) {

        if (batchSize < 1) {
            throw new IllegalArgumentException(
                    "Outbox batch size must be positive");
        }

        this.processor = processor;
        this.batchSize = batchSize;
    }

    @Scheduled(
            fixedDelayString =
                    "${euroflow.outbox.poll-interval-ms:2000}"
    )
    public void publishPendingEvents() {

        for (int i = 0; i < batchSize; i++) {

            if (!processor.processNext()) {
                break;
            }
        }
    }
}
