package com.euroflow.order.api;

import com.euroflow.order.application.CreateOrderCommand;
import com.euroflow.order.application.OrderService;
import com.euroflow.order.domain.Order;
import com.euroflow.order.infrastructure.security.EntraJwtAuthenticationConverter;
import com.euroflow.order.infrastructure.security.JwtTenantResolver;
import com.euroflow.order.infrastructure.security.SecurityConfiguration;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AuthenticatedOrderController.class)
@ActiveProfiles("secure-test")
@Import({
        SecurityConfiguration.class,
        EntraJwtAuthenticationConverter.class,
        JwtTenantResolver.class,
        GlobalExceptionHandler.class
})
class OrderAuthorizationTest {

    private static final String BASE_URL = "/api/v1/orders";

    private final UUID tenantId = UUID.randomUUID();

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private OrderService orderService;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @ParameterizedTest
    @ValueSource(strings = {
            "ROLE_Orders.Read",
            "ROLE_Orders.Admin",
            "SCOPE_Orders.Read.Delegated"
    })
    void shouldAllowReadPermission(String authority)
            throws Exception {

        when(orderService.getOrders(tenantId))
                .thenReturn(List.of());

        mockMvc.perform(get(BASE_URL)
                        .with(jwt()
                                .authorities(
                                        new SimpleGrantedAuthority(authority)
                                )
                                .jwt(token -> token.claim(
                                        "tid", tenantId.toString()
                                ))))
                .andExpect(status().isOk());

        verify(orderService).getOrders(tenantId);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "ROLE_Orders.Write",
            "SCOPE_Orders.Write.Delegated",
            "ROLE_Unknown",
            "SCOPE_Unknown"
    })
    void shouldRejectUnauthorizedRead(String authority)
            throws Exception {

        mockMvc.perform(get(BASE_URL)
                        .with(jwt()
                                .authorities(
                                        new SimpleGrantedAuthority(authority)
                                )
                                .jwt(token -> token.claim(
                                        "tid", tenantId.toString()
                                ))))
                .andExpect(status().isForbidden());

        verifyNoInteractions(orderService);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "ROLE_Orders.Write",
            "ROLE_Orders.Admin",
            "SCOPE_Orders.Write.Delegated"
    })
    void shouldAllowWritePermission(String authority)
            throws Exception {

        when(orderService.createOrder(any(CreateOrderCommand.class)))
                .thenReturn(new Order(tenantId, "REF-001"));

        mockMvc.perform(post(BASE_URL)
                        .with(jwt()
                                .authorities(
                                        new SimpleGrantedAuthority(authority)
                                )
                                .jwt(token -> token.claim(
                                        "tid", tenantId.toString()
                                )))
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

    @ParameterizedTest
    @ValueSource(strings = {
            "ROLE_Orders.Read",
            "SCOPE_Orders.Read.Delegated",
            "ROLE_Unknown",
            "SCOPE_Unknown"
    })
    void shouldRejectUnauthorizedWrite(String authority)
            throws Exception {

        mockMvc.perform(post(BASE_URL)
                        .with(jwt()
                                .authorities(
                                        new SimpleGrantedAuthority(authority)
                                )
                                .jwt(token -> token.claim(
                                        "tid", tenantId.toString()
                                )))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "customerReference": "REF-001"
                                }
                                """))
                .andExpect(status().isForbidden());

        verifyNoInteractions(orderService);
    }

    @Test
    void shouldRejectUnauthenticatedRead() throws Exception {

        mockMvc.perform(get(BASE_URL))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(orderService);
    }

    @Test
    void shouldRejectUnauthenticatedWrite() throws Exception {

        mockMvc.perform(post(BASE_URL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "customerReference": "REF-001"
                                }
                                """))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(orderService);
    }

    @Test
    void shouldDenyUnsupportedHttpMethod() throws Exception {

        mockMvc.perform(delete(BASE_URL + "/" + UUID.randomUUID())
                        .with(jwt()
                                .authorities(
                                        new SimpleGrantedAuthority(
                                                "ROLE_Orders.Admin"
                                        )
                                )
                                .jwt(token -> token.claim(
                                        "tid", tenantId.toString()
                                ))))
                .andExpect(status().isForbidden());

        verifyNoInteractions(orderService);
    }

    @Test
    void shouldAllowPublicHealthEndpoint() throws Exception {

        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isNotFound());
    }

    @Test
    void shouldRejectUnauthorizedMetricsAccess() throws Exception {

        mockMvc.perform(get("/actuator/prometheus")
                        .with(jwt().authorities(
                                new SimpleGrantedAuthority(
                                        "ROLE_Orders.Admin"
                                )
                        )))
                .andExpect(status().isForbidden());
    }

    @Test
    void shouldRejectAuthenticatedUserWithoutPermissions()
            throws Exception {

        mockMvc.perform(get(BASE_URL)
                        .with(jwt()
                                .authorities(List.of())
                                .jwt(token -> token.claim(
                                        "tid", tenantId.toString()
                                ))))
                .andExpect(status().isForbidden());

        verifyNoInteractions(orderService);
    }
}
