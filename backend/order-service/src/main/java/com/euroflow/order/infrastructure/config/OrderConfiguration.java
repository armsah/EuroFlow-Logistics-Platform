package com.euroflow.order.infrastructure.config;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.euroflow.order.application.OrderEventOutbox;
import com.euroflow.order.application.OrderService;
import com.euroflow.order.domain.OrderRepository;

@Configuration
public class OrderConfiguration {

    @Bean
    public OrderService orderService(
            OrderRepository repository,
            ObjectProvider<OrderEventOutbox> outbox) {

        return new OrderService(
                repository,
                outbox.getIfAvailable()
        );
    }
}
