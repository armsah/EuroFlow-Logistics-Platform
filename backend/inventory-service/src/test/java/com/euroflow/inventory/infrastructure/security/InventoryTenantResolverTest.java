package com.euroflow.inventory.infrastructure.security;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.jwt.Jwt;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class InventoryTenantResolverTest {

    private final InventoryTenantResolver resolver =
            new InventoryTenantResolver();

    @Test
    void shouldResolveValidTenant() {

        UUID tenantId = UUID.randomUUID();

        Jwt jwt = Jwt.withTokenValue("test-token")
                .header("alg", "RS256")
                .claim("tid", tenantId.toString())
                .build();

        assertEquals(
                tenantId,
                resolver.resolveTenantId(jwt)
        );
    }

    @Test
    void shouldRejectMissingJwt() {

        assertThrows(
                AccessDeniedException.class,
                () -> resolver.resolveTenantId(null)
        );
    }

    @Test
    void shouldRejectMissingTenantClaim() {

        Jwt jwt = Jwt.withTokenValue("test-token")
                .header("alg", "RS256")
                .claim("sub", "test-user")
                .build();

        assertThrows(
                AccessDeniedException.class,
                () -> resolver.resolveTenantId(jwt)
        );
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "",
            " ",
            "invalid-uuid",
            "12345",
            "tenant-a",
            "1-1-1-1-1"
    })
    void shouldRejectInvalidTenantClaim(String tenantId) {

        Jwt jwt = Jwt.withTokenValue("test-token")
                .header("alg", "RS256")
                .claim("tid", tenantId)
                .build();

        assertThrows(
                AccessDeniedException.class,
                () -> resolver.resolveTenantId(jwt)
        );
    }

    @Test
    void shouldRejectNonStringTenantClaim() {

        Jwt jwt = Jwt.withTokenValue("test-token")
                .header("alg", "RS256")
                .claim("tid", 12345)
                .build();

        assertThrows(
                AccessDeniedException.class,
                () -> resolver.resolveTenantId(jwt)
        );
    }
}
