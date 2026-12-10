package com.euroflow.order.infrastructure.security;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class JwtTenantResolver {

    public UUID resolveTenantId(Jwt jwt) {

        if (jwt == null) {
            throw new AccessDeniedException(
                    "Authenticated JWT is required"
            );
        }

        Object tenantClaim = jwt.getClaims().get("tid");

        if (!(tenantClaim instanceof String tenantId)
                || tenantId.isBlank()) {

            throw new AccessDeniedException(
                    "Tenant claim is required"
            );
        }

        try {
            UUID resolvedTenantId = UUID.fromString(tenantId);

            if (!resolvedTenantId.toString()
                    .equalsIgnoreCase(tenantId)) {

                throw new IllegalArgumentException(
                        "Invalid UUID format"
                );
            }

            return resolvedTenantId;

        } catch (IllegalArgumentException exception) {

            throw new AccessDeniedException(
                    "Invalid tenant claim"
            );
        }
    }
}
