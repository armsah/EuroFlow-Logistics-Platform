package com.euroflow.order.infrastructure.security;

import org.junit.jupiter.api.Test;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EntraJwtAuthenticationConverterTest {

    private final EntraJwtAuthenticationConverter converter =
            new EntraJwtAuthenticationConverter();

    @Test
    void shouldConvertReadRole() {

        assertEquals(
                Set.of("ROLE_Orders.Read"),
                authorities(createJwt(List.of("Orders.Read"), ""))
        );
    }

    @Test
    void shouldConvertWriteRole() {

        assertEquals(
                Set.of("ROLE_Orders.Write"),
                authorities(createJwt(List.of("Orders.Write"), ""))
        );
    }

    @Test
    void shouldConvertAdminRole() {

        assertEquals(
                Set.of("ROLE_Orders.Admin"),
                authorities(createJwt(List.of("Orders.Admin"), ""))
        );
    }

    @Test
    void shouldConvertMultipleRoles() {

        assertEquals(
                Set.of(
                        "ROLE_Orders.Read",
                        "ROLE_Orders.Write"
                ),
                authorities(createJwt(
                        List.of("Orders.Read", "Orders.Write"),
                        ""
                ))
        );
    }

    @Test
    void shouldConvertDelegatedScopes() {

        assertEquals(
                Set.of(
                        "SCOPE_Orders.Read.Delegated",
                        "SCOPE_Orders.Write.Delegated"
                ),
                authorities(createJwt(
                        List.of(),
                        "Orders.Read.Delegated Orders.Write.Delegated"
                ))
        );
    }

    @Test
    void shouldCombineRolesAndScopes() {

        assertEquals(
                Set.of(
                        "ROLE_Orders.Admin",
                        "SCOPE_Orders.Read.Delegated"
                ),
                authorities(createJwt(
                        List.of("Orders.Admin"),
                        "Orders.Read.Delegated"
                ))
        );
    }

    @Test
    void shouldIgnoreUnknownRoles() {

        assertTrue(
                authorities(createJwt(
                        List.of("Unknown.Admin", "SuperUser"),
                        ""
                )).isEmpty()
        );
    }

    @Test
    void shouldDeduplicateRoles() {

        assertEquals(
                Set.of("ROLE_Orders.Read"),
                authorities(createJwt(
                        List.of("Orders.Read", "Orders.Read"),
                        ""
                ))
        );
    }

    @Test
    void shouldHandleMissingPermissionClaims() {

        Jwt jwt = Jwt.withTokenValue("test-token")
                .header("alg", "RS256")
                .claim("sub", "test-user")
                .build();

        assertTrue(authorities(jwt).isEmpty());
    }

    @Test
    void shouldIgnoreMalformedRolesClaim() {

        Jwt jwt = Jwt.withTokenValue("test-token")
                .header("alg", "RS256")
                .claim("sub", "test-user")
                .claim("roles", "Orders.Admin")
                .build();

        assertTrue(authorities(jwt).isEmpty());
    }

    private Set<String> authorities(Jwt jwt) {

        return converter.convert(jwt)
                .getAuthorities()
                .stream()
                .map(GrantedAuthority::getAuthority)
                .collect(Collectors.toSet());
    }

    private Jwt createJwt(List<String> roles, String scopes) {

        return Jwt.withTokenValue("test-token")
                .header("alg", "RS256")
                .claim("sub", "test-user")
                .claim("roles", roles)
                .claim("scp", scopes)
                .build();
    }
}
