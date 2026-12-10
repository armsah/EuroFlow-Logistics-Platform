package com.euroflow.shipment.infrastructure.security;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ShipmentJwtAuthenticationConverterTest {

    private final ShipmentJwtAuthenticationConverter converter =
            new ShipmentJwtAuthenticationConverter();

    private Jwt.Builder jwtBuilder() {

        return Jwt.withTokenValue("test-token")
                .header("alg", "RS256")
                .subject("test-user");
    }

    private Set<String> authorities(Jwt jwt) {

        return converter.convert(jwt)
                .getAuthorities()
                .stream()
                .map(GrantedAuthority::getAuthority)
                .collect(Collectors.toSet());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "Shipments.Read",
            "Shipments.Write",
            "Shipments.Admin"
    })
    void shouldConvertAllowedRoles(String role) {

        Jwt jwt = jwtBuilder()
                .claim("roles", List.of(role))
                .build();

        assertTrue(authorities(jwt).contains("ROLE_" + role));
    }

    @Test
    void shouldConvertDelegatedScopes() {

        Jwt jwt = jwtBuilder()
                .claim(
                        "scp",
                        "Shipments.Read.Delegated Shipments.Write.Delegated"
                )
                .build();

        assertEquals(
                Set.of(
                        ShipmentAuthorities.SCOPE_READ,
                        ShipmentAuthorities.SCOPE_WRITE
                ),
                authorities(jwt)
        );
    }

    @Test
    void shouldIgnoreUnknownRoles() {

        Jwt jwt = jwtBuilder()
                .claim(
                        "roles",
                        List.of("Orders.Admin", "Unknown.Admin")
                )
                .build();

        assertTrue(authorities(jwt).isEmpty());
    }

    @Test
    void shouldCombineRolesAndScopes() {

        Jwt jwt = jwtBuilder()
                .claim("roles", List.of("Shipments.Admin"))
                .claim("scp", "Shipments.Read.Delegated")
                .build();

        assertEquals(
                Set.of(
                        ShipmentAuthorities.ROLE_ADMIN,
                        ShipmentAuthorities.SCOPE_READ
                ),
                authorities(jwt)
        );
    }

    @Test
    void shouldDeduplicateRoles() {

        Jwt jwt = jwtBuilder()
                .claim(
                        "roles",
                        List.of("Shipments.Read", "Shipments.Read")
                )
                .build();

        assertEquals(
                Set.of(ShipmentAuthorities.ROLE_READ),
                authorities(jwt)
        );
    }

    @Test
    void shouldHandleMissingPermissions() {

        assertTrue(
                authorities(jwtBuilder().build()).isEmpty()
        );
    }

    @Test
    void shouldIgnoreMalformedRoleClaim() {

        Jwt jwt = jwtBuilder()
                .claim("roles", "Shipments.Admin")
                .build();

        assertTrue(authorities(jwt).isEmpty());
    }
}
