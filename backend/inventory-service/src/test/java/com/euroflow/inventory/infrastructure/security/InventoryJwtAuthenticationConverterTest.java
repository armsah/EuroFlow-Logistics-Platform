package com.euroflow.inventory.infrastructure.security;

import org.junit.jupiter.api.Test;

import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InventoryJwtAuthenticationConverterTest {

    private final InventoryJwtAuthenticationConverter converter =
            new InventoryJwtAuthenticationConverter();

    @Test
    void shouldConvertReaderRole() {

        assertEquals(
                Set.of("ROLE_Inventory.Read"),
                authorities(
                        jwt(List.of("Inventory.Read"), "")
                )
        );
    }

    @Test
    void shouldConvertWriterRole() {

        assertEquals(
                Set.of("ROLE_Inventory.Write"),
                authorities(
                        jwt(List.of("Inventory.Write"), "")
                )
        );
    }

    @Test
    void shouldConvertAdministratorRole() {

        assertEquals(
                Set.of("ROLE_Inventory.Admin"),
                authorities(
                        jwt(List.of("Inventory.Admin"), "")
                )
        );
    }

    @Test
    void shouldConvertMultipleRoles() {

        assertEquals(
                Set.of(
                        "ROLE_Inventory.Read",
                        "ROLE_Inventory.Write"
                ),
                authorities(
                        jwt(
                                List.of(
                                        "Inventory.Read",
                                        "Inventory.Write"
                                ),
                                ""
                        )
                )
        );
    }

    @Test
    void shouldConvertDelegatedScopes() {

        assertEquals(
                Set.of(
                        "SCOPE_Inventory.Read.Delegated",
                        "SCOPE_Inventory.Write.Delegated"
                ),
                authorities(
                        jwt(
                                List.of(),
                                "Inventory.Read.Delegated "
                                        + "Inventory.Write.Delegated"
                        )
                )
        );
    }

    @Test
    void shouldIgnoreOrderServiceRoles() {

        assertTrue(
                authorities(
                        jwt(
                                List.of(
                                        "Orders.Read",
                                        "Orders.Admin"
                                ),
                                ""
                        )
                ).isEmpty()
        );
    }

    @Test
    void shouldIgnoreUnknownRoles() {

        assertTrue(
                authorities(
                        jwt(List.of("Unknown.Admin"), "")
                ).isEmpty()
        );
    }

    @Test
    void shouldDeduplicateRoles() {

        assertEquals(
                Set.of("ROLE_Inventory.Read"),
                authorities(
                        jwt(
                                List.of(
                                        "Inventory.Read",
                                        "Inventory.Read"
                                ),
                                ""
                        )
                )
        );
    }

    @Test
    void shouldHandleMissingPermissions() {

        Jwt jwt = Jwt.withTokenValue("test-token")
                .header("alg", "RS256")
                .claim("sub", "test-user")
                .build();

        assertTrue(authorities(jwt).isEmpty());
    }

    @Test
    void shouldIgnoreMalformedRoleClaim() {

        Jwt jwt = Jwt.withTokenValue("test-token")
                .header("alg", "RS256")
                .claim("roles", "Inventory.Admin")
                .build();

        assertTrue(authorities(jwt).isEmpty());
    }

    private Jwt jwt(List<String> roles, String scopes) {

        return Jwt.withTokenValue("test-token")
                .header("alg", "RS256")
                .claim("roles", roles)
                .claim("scp", scopes)
                .build();
    }

    private Set<String> authorities(Jwt jwt) {

        return converter.convert(jwt)
                .getAuthorities()
                .stream()
                .map(GrantedAuthority::getAuthority)
                .collect(Collectors.toSet());
    }
}
