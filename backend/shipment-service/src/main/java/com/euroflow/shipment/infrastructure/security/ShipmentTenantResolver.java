package com.euroflow.shipment.infrastructure.security;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class ShipmentTenantResolver {

    public UUID resolveTenantId(Jwt jwt) {

        if (jwt == null) {
            throw new AccessDeniedException("JWT is required");
        }

        Object claim = jwt.getClaims().get("tid");

        if (!(claim instanceof String tenant)
                || tenant.isBlank()) {

            throw new AccessDeniedException(
                    "Valid tenant claim is required"
            );
        }

        try {

            UUID tenantId = UUID.fromString(tenant);

            if (!tenantId.toString().equalsIgnoreCase(tenant)) {

                throw new AccessDeniedException(
                        "Invalid tenant claim"
                );
            }

            return tenantId;

        } catch (IllegalArgumentException exception) {

            throw new AccessDeniedException(
                    "Invalid tenant claim"
            );
        }
    }
}
