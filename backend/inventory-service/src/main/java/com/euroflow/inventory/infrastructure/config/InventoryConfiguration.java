package com.euroflow.inventory.infrastructure.config;

import com.euroflow.inventory.application.InventoryService;
import com.euroflow.inventory.domain.InventoryRepository;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class InventoryConfiguration {

    @Bean
    public InventoryService inventoryService(
            InventoryRepository repository) {

        return new InventoryService(repository);
    }
}
