package com.euroflow.inventory.infrastructure.messaging;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;

@Configuration
public class KafkaConsumerConfiguration {

    @Bean
    public DefaultErrorHandler kafkaErrorHandler() {

        var handler = new DefaultErrorHandler(
                new FixedBackOff(
                        2000L,
                        FixedBackOff.UNLIMITED_ATTEMPTS
                )
        );

        handler.setClassifications(
                java.util.Map.of(), true);

        handler.setAckAfterHandle(false);

        return handler;
    }
}