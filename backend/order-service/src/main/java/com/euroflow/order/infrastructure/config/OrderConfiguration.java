package com.euroflow.order.infrastructure.config;

import com.euroflow.order.application.OrderService;
import com.euroflow.order.domain.OrderRepository;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OrderConfiguration {

    @Bean
    public OrderService orderService(OrderRepository orderRepository) {
        return new OrderService(orderRepository);
    }
}