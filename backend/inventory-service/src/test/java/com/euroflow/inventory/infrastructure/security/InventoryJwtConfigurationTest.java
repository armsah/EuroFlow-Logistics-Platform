package com.euroflow.inventory.infrastructure.security;

import org.junit.jupiter.api.Test;

import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.Jwt;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InventoryJwtConfigurationTest {

    private static final String ISSUER =
            "https://login.microsoftonline.com/test-tenant/v2.0";

    private static final String AUDIENCE =
            "euroflow-api";

    private final OAuth2TokenValidator<Jwt> validator =
            InventoryJwtConfiguration.createValidator(
                    ISSUER,
                    AUDIENCE
            );

    @Test
    void shouldAcceptValidTokenClaims() {

        Jwt jwt = createJwt(
                ISSUER,
                AUDIENCE,
                Instant.now().plusSeconds(600)
        );

        assertFalse(validator.validate(jwt).hasErrors());
    }

    @Test
    void shouldRejectWrongIssuer() {

        Jwt jwt = createJwt(
                "https://untrusted.example",
                AUDIENCE,
                Instant.now().plusSeconds(600)
        );

        assertTrue(validator.validate(jwt).hasErrors());
    }

    @Test
    void shouldRejectWrongAudience() {

        Jwt jwt = createJwt(
                ISSUER,
                "another-api",
                Instant.now().plusSeconds(600)
        );

        assertTrue(validator.validate(jwt).hasErrors());
    }

    @Test
    void shouldRejectExpiredToken() {

        Jwt jwt = createJwt(
                ISSUER,
                AUDIENCE,
                Instant.now().minusSeconds(600)
        );

        assertTrue(validator.validate(jwt).hasErrors());
    }

    @Test
    void shouldRejectMissingExpiration() {

        Jwt jwt = Jwt.withTokenValue("test-token")
                .header("alg", "RS256")
                .issuer(ISSUER)
                .audience(List.of(AUDIENCE))
                .build();

        assertTrue(validator.validate(jwt).hasErrors());
    }

    @Test
    void shouldRejectFutureNotBefore() {

        Jwt jwt = Jwt.withTokenValue("test-token")
                .header("alg", "RS256")
                .issuer(ISSUER)
                .audience(List.of(AUDIENCE))
                .notBefore(Instant.now().plusSeconds(600))
                .expiresAt(Instant.now().plusSeconds(1200))
                .build();

        assertTrue(validator.validate(jwt).hasErrors());
    }

    @Test
    void shouldRejectMissingIssuerConfiguration() {

        assertThrows(
                IllegalArgumentException.class,
                () -> InventoryJwtConfiguration
                        .createValidator("", AUDIENCE)
        );
    }

    @Test
    void shouldRejectMissingAudienceConfiguration() {

        assertThrows(
                IllegalArgumentException.class,
                () -> InventoryJwtConfiguration
                        .createValidator(ISSUER, "")
        );
    }

    private Jwt createJwt(
            String issuer,
            String audience,
            Instant expiration) {

        return Jwt.withTokenValue("test-token")
                .header("alg", "RS256")
                .issuer(issuer)
                .audience(List.of(audience))
                .issuedAt(Instant.now().minusSeconds(1200))
                .expiresAt(expiration)
                .build();
    }
}
