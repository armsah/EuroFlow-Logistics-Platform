package com.euroflow.order.api;

import com.euroflow.order.application.CreateOrderCommand;
import com.euroflow.order.application.OrderService;
import com.euroflow.order.domain.Order;
import com.euroflow.order.infrastructure.security.EntraJwtAuthenticationConverter;
import com.euroflow.order.infrastructure.security.JwtConfiguration;
import com.euroflow.order.infrastructure.security.JwtTenantResolver;
import com.euroflow.order.infrastructure.security.SecurityConfiguration;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;

import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;

import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AuthenticatedOrderController.class)
@ActiveProfiles("secure-test")
@Import({
        SecurityConfiguration.class,
        JwtTenantResolver.class,
        EntraJwtAuthenticationConverter.class,
        GlobalExceptionHandler.class,
        JwtSecurityIntegrationTest.DecoderConfiguration.class
})
class JwtSecurityIntegrationTest {

    private static final String BASE_URL = "/api/v1/orders";

    private static final String ISSUER =
            "https://issuer.example.test/v2.0";

    private static final String AUDIENCE =
            "euroflow-order-api";

    private static final KeyPair TRUSTED_KEYS =
            generateKeyPair();

    private static final KeyPair UNTRUSTED_KEYS =
            generateKeyPair();

    private final UUID tenantId = UUID.randomUUID();

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private OrderService orderService;

    @TestConfiguration(proxyBeanMethods = false)
    static class DecoderConfiguration {

        @Bean
        JwtDecoder jwtDecoder() {

            NimbusJwtDecoder decoder = NimbusJwtDecoder
                    .withPublicKey(
                            (RSAPublicKey) TRUSTED_KEYS.getPublic()
                    )
                    .build();

            decoder.setJwtValidator(
                    JwtConfiguration.createValidator(
                            ISSUER,
                            AUDIENCE
                    )
            );

            return decoder;
        }
    }

    @Test
    void shouldAcceptValidSignedReadToken() throws Exception {

        when(orderService.getOrders(tenantId))
                .thenReturn(List.of());

        String token = validToken(
                List.of("Orders.Read"),
                ""
        );

        mockMvc.perform(get(BASE_URL)
                        .header(
                                HttpHeaders.AUTHORIZATION,
                                "Bearer " + token
                        ))
                .andExpect(status().isOk());

        verify(orderService).getOrders(tenantId);
    }

    @Test
    void shouldAcceptValidSignedWriteToken() throws Exception {

        when(orderService.createOrder(any(CreateOrderCommand.class)))
                .thenReturn(new Order(tenantId, "REF-001"));

        String token = validToken(
                List.of("Orders.Write"),
                ""
        );

        mockMvc.perform(post(BASE_URL)
                        .header(
                                HttpHeaders.AUTHORIZATION,
                                "Bearer " + token
                        )
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "customerReference": "REF-001"
                                }
                                """))
                .andExpect(status().isCreated());

        verify(orderService).createOrder(
                new CreateOrderCommand(tenantId, "REF-001")
        );
    }

    @Test
    void shouldAcceptValidDelegatedScope() throws Exception {

        when(orderService.getOrders(tenantId))
                .thenReturn(List.of());

        String token = validToken(
                List.of(),
                "Orders.Read.Delegated"
        );

        mockMvc.perform(get(BASE_URL)
                        .header(
                                HttpHeaders.AUTHORIZATION,
                                "Bearer " + token
                        ))
                .andExpect(status().isOk());

        verify(orderService).getOrders(tenantId);
    }

    @Test
    void shouldRejectInvalidSignature() throws Exception {

        String token = createToken(
                UNTRUSTED_KEYS,
                ISSUER,
                AUDIENCE,
                Instant.now().plusSeconds(300),
                Instant.now().minusSeconds(10),
                tenantId.toString(),
                List.of("Orders.Read"),
                ""
        );

        assertUnauthorized(token);
    }

    @Test
    void shouldRejectInvalidIssuer() throws Exception {

        String token = createToken(
                TRUSTED_KEYS,
                "https://untrusted.example.test",
                AUDIENCE,
                Instant.now().plusSeconds(300),
                Instant.now().minusSeconds(10),
                tenantId.toString(),
                List.of("Orders.Read"),
                ""
        );

        assertUnauthorized(token);
    }

    @Test
    void shouldRejectInvalidAudience() throws Exception {

        String token = createToken(
                TRUSTED_KEYS,
                ISSUER,
                "another-api",
                Instant.now().plusSeconds(300),
                Instant.now().minusSeconds(10),
                tenantId.toString(),
                List.of("Orders.Read"),
                ""
        );

        assertUnauthorized(token);
    }

    @Test
    void shouldRejectExpiredToken() throws Exception {

        String token = createToken(
                TRUSTED_KEYS,
                ISSUER,
                AUDIENCE,
                Instant.now().minusSeconds(300),
                Instant.now().minusSeconds(600),
                tenantId.toString(),
                List.of("Orders.Read"),
                ""
        );

        assertUnauthorized(token);
    }

    @Test
    void shouldRejectTokenWithoutExpiration() throws Exception {

        String token = createToken(
                TRUSTED_KEYS,
                ISSUER,
                AUDIENCE,
                null,
                Instant.now().minusSeconds(10),
                tenantId.toString(),
                List.of("Orders.Read"),
                ""
        );

        assertUnauthorized(token);
    }

    @Test
    void shouldRejectTokenNotYetValid() throws Exception {

        String token = createToken(
                TRUSTED_KEYS,
                ISSUER,
                AUDIENCE,
                Instant.now().plusSeconds(900),
                Instant.now().plusSeconds(300),
                tenantId.toString(),
                List.of("Orders.Read"),
                ""
        );

        assertUnauthorized(token);
    }

    @Test
    void shouldRejectMalformedBearerToken() throws Exception {

        assertUnauthorized("invalid.jwt.token");
    }

    @Test
    void shouldRejectValidTokenWithoutPermissions()
            throws Exception {

        String token = validToken(List.of(), "");

        mockMvc.perform(get(BASE_URL)
                        .header(
                                HttpHeaders.AUTHORIZATION,
                                "Bearer " + token
                        ))
                .andExpect(status().isForbidden());

        verifyNoInteractions(orderService);
    }

    @Test
    void shouldRejectValidTokenWithoutTenantClaim()
            throws Exception {

        String token = createToken(
                TRUSTED_KEYS,
                ISSUER,
                AUDIENCE,
                Instant.now().plusSeconds(300),
                Instant.now().minusSeconds(10),
                null,
                List.of("Orders.Read"),
                ""
        );

        mockMvc.perform(get(BASE_URL)
                        .header(
                                HttpHeaders.AUTHORIZATION,
                                "Bearer " + token
                        ))
                .andExpect(status().isForbidden());

        verifyNoInteractions(orderService);
    }

    @Test
    void shouldIgnoreForgedTenantHeaderWithSignedToken()
            throws Exception {

        UUID forgedTenantId = UUID.randomUUID();

        when(orderService.getOrders(tenantId))
                .thenReturn(List.of());

        String token = validToken(
                List.of("Orders.Read"),
                ""
        );

        mockMvc.perform(get(BASE_URL)
                        .header(
                                HttpHeaders.AUTHORIZATION,
                                "Bearer " + token
                        )
                        .header(
                                "X-Tenant-Id",
                                forgedTenantId.toString()
                        ))
                .andExpect(status().isOk());

        verify(orderService).getOrders(tenantId);

        verify(orderService, never())
                .getOrders(forgedTenantId);
    }

    private void assertUnauthorized(String token)
            throws Exception {

        mockMvc.perform(get(BASE_URL)
                        .header(
                                HttpHeaders.AUTHORIZATION,
                                "Bearer " + token
                        ))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(orderService);
    }

    private String validToken(
            List<String> roles,
            String scopes) throws JOSEException {

        return createToken(
                TRUSTED_KEYS,
                ISSUER,
                AUDIENCE,
                Instant.now().plusSeconds(300),
                Instant.now().minusSeconds(10),
                tenantId.toString(),
                roles,
                scopes
        );
    }

    private String createToken(
            KeyPair keyPair,
            String issuer,
            String audience,
            Instant expiration,
            Instant notBefore,
            String tenant,
            List<String> roles,
            String scopes) throws JOSEException {

        JWTClaimsSet.Builder claims = new JWTClaimsSet.Builder()
                .issuer(issuer)
                .audience(audience)
                .subject("test-user")
                .issueTime(Date.from(
                        Instant.now().minusSeconds(600)
                ))
                .notBeforeTime(Date.from(notBefore))
                .jwtID(UUID.randomUUID().toString())
                .claim("roles", roles)
                .claim("scp", scopes);

        if (expiration != null) {

            claims.expirationTime(Date.from(expiration));
        }

        if (tenant != null) {

            claims.claim("tid", tenant);
        }

        SignedJWT signedJwt = new SignedJWT(
                new JWSHeader.Builder(JWSAlgorithm.RS256)
                        .type(JOSEObjectType.JWT)
                        .build(),
                claims.build()
        );

        signedJwt.sign(
                new RSASSASigner(
                        (RSAPrivateKey) keyPair.getPrivate()
                )
        );

        return signedJwt.serialize();
    }

    private static KeyPair generateKeyPair() {

        try {

            KeyPairGenerator generator =
                    KeyPairGenerator.getInstance("RSA");

            generator.initialize(2048);

            return generator.generateKeyPair();

        } catch (Exception exception) {

            throw new IllegalStateException(
                    "Failed to generate RSA test keys",
                    exception
            );
        }
    }
}
