package com.euroflow.inventory.infrastructure.security;

import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Set;

@Component
public class InventoryJwtAuthenticationConverter
        implements Converter<Jwt, AbstractAuthenticationToken> {

    private static final Set<String> ALLOWED_ROLES = Set.of(
            InventoryAuthorities.READ,
            InventoryAuthorities.WRITE,
            InventoryAuthorities.ADMIN
    );

    private final JwtGrantedAuthoritiesConverter scopeConverter =
            new JwtGrantedAuthoritiesConverter();

    @Override
    public AbstractAuthenticationToken convert(Jwt jwt) {

        Set<GrantedAuthority> authorities =
                new LinkedHashSet<>();

        Collection<GrantedAuthority> scopes =
                scopeConverter.convert(jwt);

        if (scopes != null) {
            authorities.addAll(scopes);
        }

        Object roles = jwt.getClaims().get("roles");

        if (roles instanceof Collection<?> values) {

            for (Object value : values) {

                if (value instanceof String role
                        && ALLOWED_ROLES.contains(role)) {

                    authorities.add(
                            new SimpleGrantedAuthority(
                                    "ROLE_" + role
                            )
                    );
                }
            }
        }

        return new JwtAuthenticationToken(
                jwt,
                authorities
        );
    }
}
