package com.euroflow.order.infrastructure.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;

import jakarta.annotation.PostConstruct;

@Component
public class SecurityProfileGuard {

    private final Environment environment;
    private final String serverAddress;

    public SecurityProfileGuard(
            Environment environment,
            @Value("${server.address:}") String serverAddress) {

        this.environment = environment;
        this.serverAddress = serverAddress;
    }

    @PostConstruct
    public void validateSecurityProfiles() {

        boolean localProfile = environment.acceptsProfiles(
                Profiles.of("local")
        );

        boolean productionProfile = environment.acceptsProfiles(
                Profiles.of("prod", "production", "azure", "aws")
        );

        if (localProfile && productionProfile) {

            throw new IllegalStateException(
                    "Local security profile cannot be enabled "
                            + "in production environments"
            );
        }

        if (localProfile
                && !"127.0.0.1".equals(serverAddress)
                && !"::1".equals(serverAddress)) {

            throw new IllegalStateException(
                    "Local security profile requires "
                            + "a loopback server address"
            );
        }
    }
}
