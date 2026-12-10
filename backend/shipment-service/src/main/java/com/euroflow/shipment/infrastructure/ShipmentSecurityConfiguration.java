package com.euroflow.shipment.infrastructure;

import com.euroflow.shipment.infrastructure.security.ShipmentAuthorities;
import com.euroflow.shipment.infrastructure.security.ShipmentJwtAuthenticationConverter;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;

import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
@EnableWebSecurity
public class ShipmentSecurityConfiguration {

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            ShipmentJwtAuthenticationConverter converter)
            throws Exception {

        http
                .csrf(AbstractHttpConfigurer::disable)

                .formLogin(AbstractHttpConfigurer::disable)

                .httpBasic(AbstractHttpConfigurer::disable)

                .sessionManagement(session ->
                        session.sessionCreationPolicy(
                                SessionCreationPolicy.STATELESS
                        )
                )

                .authorizeHttpRequests(authorize -> authorize

                        .requestMatchers(
                                "/actuator/health",
                                "/actuator/health/**"
                        ).permitAll()

                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/v1/shipments",
                                "/api/v1/shipments/**"
                        ).hasAnyAuthority(
                                ShipmentAuthorities.ROLE_READ,
                                ShipmentAuthorities.ROLE_ADMIN,
                                ShipmentAuthorities.SCOPE_READ
                        )

                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/v1/shipments/*/actions"
                        ).hasAnyAuthority(
                                ShipmentAuthorities.ROLE_WRITE,
                                ShipmentAuthorities.ROLE_ADMIN,
                                ShipmentAuthorities.SCOPE_WRITE
                        )

                        .anyRequest().denyAll()
                )

                .oauth2ResourceServer(oauth2 ->
                        oauth2.jwt(jwt ->
                                jwt.jwtAuthenticationConverter(converter)
                        )
                );

        return http.build();
    }
}
