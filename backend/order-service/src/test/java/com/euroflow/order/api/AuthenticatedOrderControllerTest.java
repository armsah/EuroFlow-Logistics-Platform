package com.euroflow.order.api;

import com.euroflow.order.application.CreateOrderCommand;
import com.euroflow.order.application.OrderService;
import com.euroflow.order.domain.Order;
import com.euroflow.order.infrastructure.security.JwtTenantResolver;
import com.euroflow.order.infrastructure.security.SecurityConfiguration;
import com.euroflow.order.infrastructure.security.OrderAuthorities;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

@WebMvcTest(AuthenticatedOrderController.class)
@ActiveProfiles("secure-test")
@Import({
        SecurityConfiguration.class,
        JwtTenantResolver.class,
        GlobalExceptionHandler.class
})
class AuthenticatedOrderControllerTest {

    private static final String BASE_URL = "/api/v1/orders";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private OrderService orderService;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    private UUID tenantId;
    private UUID otherTenantId;
    private Order order;

    private JwtRequestPostProcessor authorizedJwt() {

        return jwt().authorities(
            new SimpleGrantedAuthority(
                    OrderAuthorities.ROLE_ADMIN
            )
        );
    }

    @BeforeEach
    void setUp() {

        tenantId = UUID.randomUUID();
        otherTenantId = UUID.randomUUID();

        order = new Order(tenantId, "REF-001");
    }

    @Test
    void shouldRejectUnauthenticatedRequest() throws Exception {

        mockMvc.perform(get(BASE_URL))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(orderService);
    }

    @Test
    void shouldCreateOrderUsingAuthenticatedTenant()
            throws Exception {

        when(orderService.createOrder(any(CreateOrderCommand.class)))
                .thenReturn(order);

        mockMvc.perform(post(BASE_URL)
                        .with(authorizedJwt().jwt(token ->
                                token.claim("tid", tenantId.toString())))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "customerReference": "REF-001"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id")
                        .value(order.getId().toString()))
                .andExpect(jsonPath("$.customerReference")
                        .value("REF-001"));

        verify(orderService).createOrder(
                new CreateOrderCommand(tenantId, "REF-001")
        );
    }

    @Test
    void shouldIgnoreForgedTenantHeader() throws Exception {

        when(orderService.getOrders(tenantId))
                .thenReturn(List.of(order));

        mockMvc.perform(get(BASE_URL)
                        .with(authorizedJwt().jwt(token ->
                                token.claim("tid", tenantId.toString())))
                        .header("X-Tenant-Id", otherTenantId.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id")
                        .value(order.getId().toString()));

        verify(orderService).getOrders(tenantId);

        verify(orderService, never())
                .getOrders(otherTenantId);
    }

    @Test
    void shouldRetrieveOrderWithinAuthenticatedTenant()
            throws Exception {

        when(orderService.getOrder(order.getId(), tenantId))
                .thenReturn(Optional.of(order));

        mockMvc.perform(get(BASE_URL + "/" + order.getId())
                        .with(authorizedJwt().jwt(token ->
                                token.claim("tid", tenantId.toString()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id")
                        .value(order.getId().toString()));

        verify(orderService).getOrder(order.getId(), tenantId);
    }

    @Test
    void shouldReturnNotFoundForCrossTenantOrder()
            throws Exception {

        when(orderService.getOrder(order.getId(), otherTenantId))
                .thenReturn(Optional.empty());

        mockMvc.perform(get(BASE_URL + "/" + order.getId())
                        .with(authorizedJwt().jwt(token ->
                                token.claim("tid", otherTenantId.toString()))))
                .andExpect(status().isNotFound());

        verify(orderService).getOrder(
                order.getId(),
                otherTenantId
        );
    }

    @Test
    void shouldRejectMissingTenantClaim() throws Exception {

        mockMvc.perform(get(BASE_URL)
                        .with(authorizedJwt()))
                .andExpect(status().isForbidden());

        verifyNoInteractions(orderService);
    }

    @Test
    void shouldRejectMalformedTenantClaim() throws Exception {

        mockMvc.perform(get(BASE_URL)
                        .with(authorizedJwt().jwt(token ->
                                token.claim("tid", "invalid-tenant"))))
                .andExpect(status().isForbidden());

        verifyNoInteractions(orderService);
    }

    @Test
    void shouldRejectHeaderWithoutAuthentication()
            throws Exception {

        mockMvc.perform(get(BASE_URL)
                        .header("X-Tenant-Id", tenantId.toString()))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(orderService);
    }

    @Test
    void shouldIgnoreForgedTenantHeaderDuringOrderCreation()
            throws Exception {

        when(orderService.createOrder(any(CreateOrderCommand.class)))
                .thenReturn(order);

        mockMvc.perform(post(BASE_URL)
                        .with(authorizedJwt().jwt(token ->
                                token.claim("tid", tenantId.toString())))
                        .header("X-Tenant-Id", otherTenantId.toString())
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

        verify(orderService, never()).createOrder(
                new CreateOrderCommand(otherTenantId, "REF-001")
        );
    }
}
