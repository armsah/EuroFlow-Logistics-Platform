package com.euroflow.inventory.infrastructure.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;

@Configuration(proxyBeanMethods = false)
@EnableWebSecurity
@Profile("observability")
public class MetricsSecurityConfiguration {

    @Bean
    @Order(0)
    SecurityFilterChain metricsSecurityFilterChain(
            HttpSecurity http) throws Exception {

        return http
                .securityMatcher("/actuator/prometheus")
                .authorizeHttpRequests(authorize -> authorize
                        .requestMatchers(
                                org.springframework.http.HttpMethod.GET,
                                "/actuator/prometheus"
                        ).permitAll()
                        .anyRequest().denyAll())
                .sessionManagement(session -> session
                        .sessionCreationPolicy(
                                SessionCreationPolicy.STATELESS))
                .requestCache(cache -> cache.disable())
                .csrf(csrf -> csrf.disable())
                .formLogin(form -> form.disable())
                .httpBasic(basic -> basic.disable())
                .build();
    }
}
