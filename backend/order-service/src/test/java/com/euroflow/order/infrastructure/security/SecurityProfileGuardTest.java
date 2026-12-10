package com.euroflow.order.infrastructure.security;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import org.springframework.mock.env.MockEnvironment;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class SecurityProfileGuardTest {

    @Test
    void shouldAllowLocalLoopbackAddress() {

        MockEnvironment environment = new MockEnvironment();

        environment.setActiveProfiles("local");

        SecurityProfileGuard guard =
                new SecurityProfileGuard(
                        environment,
                        "127.0.0.1"
                );

        assertDoesNotThrow(guard::validateSecurityProfiles);
    }

    @Test
    void shouldAllowLocalIpv6LoopbackAddress() {

        MockEnvironment environment = new MockEnvironment();

        environment.setActiveProfiles("local");

        SecurityProfileGuard guard =
                new SecurityProfileGuard(
                        environment,
                        "::1"
                );

        assertDoesNotThrow(guard::validateSecurityProfiles);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "prod",
            "production",
            "azure",
            "aws"
    })
    void shouldRejectLocalProfileInProduction(
            String productionProfile) {

        MockEnvironment environment = new MockEnvironment();

        environment.setActiveProfiles(
                "local",
                productionProfile
        );

        SecurityProfileGuard guard =
                new SecurityProfileGuard(
                        environment,
                        "127.0.0.1"
                );

        assertThrows(
                IllegalStateException.class,
                guard::validateSecurityProfiles
        );
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "",
            "0.0.0.0",
            "192.168.1.100"
    })
    void shouldRejectNonLoopbackLocalAddress(String address) {

        MockEnvironment environment = new MockEnvironment();

        environment.setActiveProfiles("local");

        SecurityProfileGuard guard =
                new SecurityProfileGuard(
                        environment,
                        address
                );

        assertThrows(
                IllegalStateException.class,
                guard::validateSecurityProfiles
        );
    }

    @Test
    void shouldAllowSecuredProductionProfile() {

        MockEnvironment environment = new MockEnvironment();

        environment.setActiveProfiles("prod", "postgres");

        SecurityProfileGuard guard =
                new SecurityProfileGuard(
                        environment,
                        "0.0.0.0"
                );

        assertDoesNotThrow(guard::validateSecurityProfiles);
    }

    @Test
    void shouldAllowDefaultSecuredEnvironment() {

        MockEnvironment environment = new MockEnvironment();

        SecurityProfileGuard guard =
                new SecurityProfileGuard(
                        environment,
                        ""
                );

        assertDoesNotThrow(guard::validateSecurityProfiles);
    }
}
