package com.euroflow.order.infrastructure.deferred;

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
public class DeferredSagaEventRelay {

    private final DeferredSagaEventProcessor processor;

    private final int batchSize;

    public DeferredSagaEventRelay(
            DeferredSagaEventProcessor processor,

            @Value("${euroflow.deferred.batch-size:20}")
            int batchSize) {

        if (batchSize < 1) {
            throw new IllegalArgumentException(
                    "Deferred event batch size must be positive");
        }

        this.processor = processor;
        this.batchSize = batchSize;
    }

    @Scheduled(
            fixedDelayString =
                    "${euroflow.deferred.poll-interval-ms:5000}"
    )
    public void processDeferredEvents() {

        for (int index = 0; index < batchSize; index++) {

            if (!processor.processNext()) {
                break;
            }
        }
    }
}
