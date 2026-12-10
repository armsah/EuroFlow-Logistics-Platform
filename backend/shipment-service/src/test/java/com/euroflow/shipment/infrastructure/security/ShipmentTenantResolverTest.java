package com.euroflow.shipment.infrastructure.security;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.jwt.Jwt;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ShipmentTenantResolverTest {

    private final ShipmentTenantResolver resolver =
            new ShipmentTenantResolver();

    private Jwt.Builder jwtBuilder() {

        return Jwt.withTokenValue("test-token")
                .header("alg", "RS256")
                .subject("test-user");
    }

    @Test
    void shouldResolveValidTenant() {

        UUID tenantId = UUID.randomUUID();

        Jwt jwt = jwtBuilder()
                .claim("tid", tenantId.toString())
                .build();

        assertEquals(
                tenantId,
                resolver.resolveTenantId(jwt)
        );
    }

    @Test
    void shouldRejectNullJwt() {

        assertThrows(
                AccessDeniedException.class,
                () -> resolver.resolveTenantId(null)
        );
    }

    @Test
    void shouldRejectMissingTenantClaim() {

        assertThrows(
                AccessDeniedException.class,
                () -> resolver.resolveTenantId(
                        jwtBuilder().build()
                )
        );
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "",
            " ",
            "invalid",
            "12345",
            "tenant-a",
            "1-1-1-1-1"
    })
    void shouldRejectMalformedTenant(String tenant) {

        Jwt jwt = jwtBuilder()
                .claim("tid", tenant)
                .build();

        assertThrows(
                AccessDeniedException.class,
                () -> resolver.resolveTenantId(jwt)
        );
    }

    @Test
    void shouldRejectNonStringTenant() {

        Jwt jwt = jwtBuilder()
                .claim("tid", 123)
                .build();

        assertThrows(
                AccessDeniedException.class,
                () -> resolver.resolveTenantId(jwt)
        );
    }
}
