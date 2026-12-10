package com.euroflow.shipment.infrastructure.security;

import org.junit.jupiter.api.Test;

import org.springframework.security.oauth2.jwt.Jwt;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ShipmentJwtConfigurationTest {

    private static final String ISSUER =
            "https://login.microsoftonline.com/test-tenant/v2.0";

    private static final String AUDIENCE =
            "euroflow-api";

    private Jwt.Builder validToken() {

        return Jwt.withTokenValue("test-token")
                .header("alg", "RS256")
                .issuer(ISSUER)
                .subject("test-user")
                .audience(List.of(AUDIENCE))
                .issuedAt(Instant.now().minusSeconds(10))
                .expiresAt(Instant.now().plusSeconds(300));
    }

    @Test
    void shouldAcceptValidToken() {

        assertFalse(
                ShipmentJwtConfiguration
                        .createValidator(ISSUER, AUDIENCE)
                        .validate(validToken().build())
                        .hasErrors()
        );
    }

    @Test
    void shouldRejectInvalidIssuer() {

        Jwt jwt = validToken()
                .issuer("https://invalid.example")
                .build();

        assertTrue(
                ShipmentJwtConfiguration
                        .createValidator(ISSUER, AUDIENCE)
                        .validate(jwt)
                        .hasErrors()
        );
    }

    @Test
    void shouldRejectInvalidAudience() {

        Jwt jwt = validToken()
                .audience(List.of("other-api"))
                .build();

        assertTrue(
                ShipmentJwtConfiguration
                        .createValidator(ISSUER, AUDIENCE)
                        .validate(jwt)
                        .hasErrors()
        );
    }

    @Test
    void shouldRejectExpiredToken() {

        Jwt jwt = validToken()
                .issuedAt(Instant.now().minusSeconds(600))
                .expiresAt(Instant.now().minusSeconds(300))
                .build();

        assertTrue(
                ShipmentJwtConfiguration
                        .createValidator(ISSUER, AUDIENCE)
                        .validate(jwt)
                        .hasErrors()
        );
    }

    @Test
    void shouldRejectMissingExpiration() {

        Jwt jwt = Jwt.withTokenValue("test-token")
                .header("alg", "RS256")
                .issuer(ISSUER)
                .subject("test-user")
                .audience(List.of(AUDIENCE))
                .build();

        assertTrue(
                ShipmentJwtConfiguration
                        .createValidator(ISSUER, AUDIENCE)
                        .validate(jwt)
                        .hasErrors()
        );
    }

    @Test
    void shouldRejectFutureNotBefore() {

        Jwt jwt = validToken()
                .notBefore(Instant.now().plusSeconds(300))
                .expiresAt(Instant.now().plusSeconds(600))
                .build();

        assertTrue(
                ShipmentJwtConfiguration
                        .createValidator(ISSUER, AUDIENCE)
                        .validate(jwt)
                        .hasErrors()
        );
    }

    @Test
    void shouldRejectEmptyIssuerConfiguration() {

        assertThrows(
                IllegalArgumentException.class,
                () -> ShipmentJwtConfiguration
                        .createValidator("", AUDIENCE)
        );
    }

    @Test
    void shouldRejectEmptyAudienceConfiguration() {

        assertThrows(
                IllegalArgumentException.class,
                () -> ShipmentJwtConfiguration
                        .createValidator(ISSUER, "")
        );
    }
}
