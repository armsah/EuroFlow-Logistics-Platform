package com.euroflow.shipment.infrastructure.config;

import com.euroflow.shipment.application.ShipmentService;
import com.euroflow.shipment.domain.ShipmentRepository;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ShipmentConfiguration {

    @Bean
    public ShipmentService shipmentService(
            ShipmentRepository repository) {

        return new ShipmentService(repository);
    }
}
