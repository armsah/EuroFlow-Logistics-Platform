package com.euroflow.inventory.infrastructure;

import com.euroflow.inventory.infrastructure.security.InventoryAuthorities;
import com.euroflow.inventory.infrastructure.security.InventoryJwtAuthenticationConverter;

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
public class InventorySecurityConfiguration {

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            InventoryJwtAuthenticationConverter converter)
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
                                "/api/v1/inventory",
                                "/api/v1/inventory/**"
                        ).hasAnyAuthority(
                                InventoryAuthorities.ROLE_READ,
                                InventoryAuthorities.ROLE_ADMIN,
                                InventoryAuthorities.SCOPE_READ
                        )

                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/v1/inventory",
                                "/api/v1/inventory/replenishments"
                        ).hasAnyAuthority(
                                InventoryAuthorities.ROLE_WRITE,
                                InventoryAuthorities.ROLE_ADMIN,
                                InventoryAuthorities.SCOPE_WRITE
                        )

                        .anyRequest().denyAll()
                )

                .oauth2ResourceServer(oauth2 ->
                        oauth2.jwt(jwt ->
                                jwt.jwtAuthenticationConverter(
                                        converter
                                )
                        )
                );

        return http.build();
    }
}
