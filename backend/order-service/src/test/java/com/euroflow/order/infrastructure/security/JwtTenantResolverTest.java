package com.euroflow.order.infrastructure.security;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.jwt.Jwt;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class JwtTenantResolverTest {

    private final JwtTenantResolver resolver =
            new JwtTenantResolver();

    @Test
    void shouldResolveValidTenantId() {

        UUID tenantId = UUID.randomUUID();

        Jwt jwt = createJwt(tenantId.toString());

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
    void shouldRejectInvalidTenantClaims(String tenantId) {

        Jwt jwt = createJwt(tenantId);

        assertThrows(
                AccessDeniedException.class,
                () -> resolver.resolveTenantId(jwt)
        );
    }

    @Test
    void shouldRejectNonStringTenantClaim() {

        Jwt jwt = Jwt.withTokenValue("test-token")
                .header("alg", "RS256")
                .claim("sub", "test-user")
                .claim("tid", 12345)
                .build();

        assertThrows(
                AccessDeniedException.class,
                () -> resolver.resolveTenantId(jwt)
        );
    }

    private Jwt createJwt(String tenantId) {

        return Jwt.withTokenValue("test-token")
                .header("alg", "RS256")
                .claim("sub", "test-user")
                .claim("tid", tenantId)
                .build();
    }
}
