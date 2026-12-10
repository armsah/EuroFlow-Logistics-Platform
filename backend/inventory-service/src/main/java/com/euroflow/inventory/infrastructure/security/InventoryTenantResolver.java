package com.euroflow.inventory.infrastructure.security;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class InventoryTenantResolver {

    public UUID resolveTenantId(Jwt jwt) {

        if (jwt == null) {
            throw new AccessDeniedException(
                    "Authenticated JWT is required"
            );
        }

        Object claim = jwt.getClaims().get("tid");

        if (!(claim instanceof String tenantId)
                || tenantId.isBlank()) {

            throw new AccessDeniedException(
                    "Valid tenant claim is required"
            );
        }

        try {

            UUID parsed = UUID.fromString(tenantId);

            if (!parsed.toString().equalsIgnoreCase(tenantId)) {
                throw new IllegalArgumentException(
                        "Noncanonical tenant identifier"
                );
            }

            return parsed;

        } catch (IllegalArgumentException exception) {

            throw new AccessDeniedException(
                    "Invalid tenant identifier"
            );
        }
    }
}
