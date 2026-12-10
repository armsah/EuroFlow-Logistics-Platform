package com.euroflow.inventory.infrastructure.messaging;

import org.apache.kafka.common.TopicPartition;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;

import com.euroflow.events.EventTopics;

@Configuration
public class KafkaConsumerConfiguration {

    @Bean
    public DefaultErrorHandler kafkaErrorHandler(
            KafkaTemplate<String, String> kafkaTemplate,

            @Value("${euroflow.messaging.retry-interval-ms:2000}")
            long retryInterval,

            @Value("${euroflow.messaging.max-retries:5}")
            long maxRetries) {

        if (retryInterval < 0 || maxRetries < 0) {

            throw new IllegalArgumentException(
                    "Invalid Kafka retry configuration");
        }

        var recoverer = new DeadLetterPublishingRecoverer(
                kafkaTemplate,
                (record, exception) -> new TopicPartition(
                        record.topic()
                                + EventTopics.DEAD_LETTER_SUFFIX,
                        record.partition()
                )
        );

        recoverer.setFailIfSendResultIsError(true);

        var errorHandler = new DefaultErrorHandler(
                recoverer,
                new FixedBackOff(
                        retryInterval,
                        maxRetries
                )
        );

        errorHandler.setAckAfterHandle(true);

        errorHandler.setResetStateOnRecoveryFailure(true);

        return errorHandler;
    }
}
