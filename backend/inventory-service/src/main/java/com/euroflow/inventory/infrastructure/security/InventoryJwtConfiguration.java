package com.euroflow.inventory.infrastructure.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

@Configuration
public class InventoryJwtConfiguration {

    @Bean
    public JwtDecoder jwtDecoder(
            @Value("${euroflow.security.jwt.issuer-uri}")
            String issuerUri,

            @Value("${euroflow.security.jwt.jwk-set-uri}")
            String jwkSetUri,

            @Value("${euroflow.security.jwt.audience}")
            String audience) {

        NimbusJwtDecoder decoder = NimbusJwtDecoder
                .withJwkSetUri(jwkSetUri)
                .jwsAlgorithm(SignatureAlgorithm.RS256)
                .build();

        decoder.setJwtValidator(
                createValidator(issuerUri, audience)
        );

        return decoder;
    }

    public static OAuth2TokenValidator<Jwt> createValidator(
            String issuerUri,
            String audience) {

        if (issuerUri == null || issuerUri.isBlank()
                || audience == null || audience.isBlank()) {

            throw new IllegalArgumentException(
                    "JWT issuer and audience are required"
            );
        }

        OAuth2TokenValidator<Jwt> issuerValidator =
                JwtValidators.createDefaultWithIssuer(issuerUri);

        OAuth2TokenValidator<Jwt> audienceValidator =
                jwt -> jwt.getAudience() != null
                        && jwt.getAudience().contains(audience)

                        ? OAuth2TokenValidatorResult.success()

                        : OAuth2TokenValidatorResult.failure(
                                new OAuth2Error(
                                        "invalid_token",
                                        "Invalid token audience",
                                        null
                                )
                        );

        OAuth2TokenValidator<Jwt> expirationValidator =
                jwt -> jwt.getExpiresAt() != null

                        ? OAuth2TokenValidatorResult.success()

                        : OAuth2TokenValidatorResult.failure(
                                new OAuth2Error(
                                        "invalid_token",
                                        "Token expiration is required",
                                        null
                                )
                        );

        return new DelegatingOAuth2TokenValidator<>(
                issuerValidator,
                audienceValidator,
                expirationValidator
        );
    }
}
