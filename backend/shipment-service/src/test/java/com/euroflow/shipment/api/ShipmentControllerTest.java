package com.euroflow.shipment.api;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.euroflow.shipment.application.ShipmentAction;
import com.euroflow.shipment.application.ShipmentNotFoundException;
import com.euroflow.shipment.application.ShipmentService;
import com.euroflow.shipment.application.ShipmentLifecycleService;
import com.euroflow.shipment.domain.Shipment;
import com.euroflow.shipment.infrastructure.ShipmentSecurityConfiguration;
import com.euroflow.shipment.infrastructure.security.ShipmentAuthorities;
import com.euroflow.shipment.infrastructure.security.ShipmentJwtAuthenticationConverter;
import com.euroflow.shipment.infrastructure.security.ShipmentTenantResolver;

@WebMvcTest(ShipmentController.class)
@Import({
        ShipmentSecurityConfiguration.class,
        ShipmentJwtAuthenticationConverter.class,
        ShipmentTenantResolver.class,
        GlobalExceptionHandler.class
})
class ShipmentControllerTest {

    private static final String BASE = "/api/v1/shipments";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ShipmentService service;

    @MockitoBean
    private ShipmentLifecycleService lifecycleService;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    private UUID tenantId;
    private Shipment shipment;

    @BeforeEach
    void setUp() {

        tenantId = UUID.randomUUID();

        shipment = new Shipment(
                tenantId,
                UUID.randomUUID(),
                "EF-TEST-001"
        );
    }

    private JwtRequestPostProcessor authorized(String authority) {

        return jwt()
                .jwt(token ->
                        token.claim("tid", tenantId.toString())
                )
                .authorities(
                        new SimpleGrantedAuthority(authority)
                );
    }

    @Test
    void shouldRejectUnauthenticatedRequest() throws Exception {

        mockMvc.perform(get(BASE))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(service);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            ShipmentAuthorities.ROLE_READ,
            ShipmentAuthorities.ROLE_ADMIN,
            ShipmentAuthorities.SCOPE_READ
    })
    void shouldAllowReadPermissions(String authority)
            throws Exception {

        when(service.getShipments(tenantId))
                .thenReturn(List.of(shipment));

        mockMvc.perform(
                        get(BASE).with(authorized(authority))
                )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id")
                        .value(shipment.getId().toString()))
                .andExpect(jsonPath("$[0].tenantId").doesNotExist());
    }

    @Test
    void shouldRejectWriteOnlyReadRequest() throws Exception {

        mockMvc.perform(
                        get(BASE).with(
                                authorized(ShipmentAuthorities.ROLE_WRITE)
                        )
                )
                .andExpect(status().isForbidden());

        verifyNoInteractions(service);
    }

    @Test
    void shouldRejectUnrelatedServiceRole() throws Exception {

        mockMvc.perform(
                        get(BASE).with(authorized("ROLE_Orders.Admin"))
                )
                .andExpect(status().isForbidden());

        verifyNoInteractions(service);
    }

    @Test
    void shouldRetrieveShipment() throws Exception {

        when(service.getShipment(
                tenantId, shipment.getId()
        )).thenReturn(Optional.of(shipment));

        mockMvc.perform(
                        get(BASE + "/" + shipment.getId())
                                .with(authorized(
                                        ShipmentAuthorities.ROLE_READ
                                ))
                )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.trackingNumber")
                        .value("EF-TEST-001"));
    }

    @Test
    void shouldReturnNotFoundForCrossTenantShipment()
            throws Exception {

        when(service.getShipment(
                tenantId, shipment.getId()
        )).thenReturn(Optional.empty());

        mockMvc.perform(
                        get(BASE + "/" + shipment.getId())
                                .with(authorized(
                                        ShipmentAuthorities.ROLE_READ
                                ))
                )
                .andExpect(status().isNotFound());
    }

    @Test
    void shouldRetrieveShipmentByOrder() throws Exception {

        when(service.getShipmentByOrder(
                tenantId, shipment.getOrderId()
        )).thenReturn(Optional.of(shipment));

        mockMvc.perform(
                        get(BASE + "/orders/" + shipment.getOrderId())
                                .with(authorized(
                                        ShipmentAuthorities.ROLE_READ
                                ))
                )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.orderId")
                        .value(shipment.getOrderId().toString()));
    }

    @Test
    void shouldRetrieveShipmentByTrackingNumber()
            throws Exception {

        when(service.getShipmentByTrackingNumber(
                tenantId, "EF-TEST-001"
        )).thenReturn(Optional.of(shipment));

        mockMvc.perform(
                        get(BASE + "/tracking")
                                .param("trackingNumber", "EF-TEST-001")
                                .with(authorized(
                                        ShipmentAuthorities.ROLE_READ
                                ))
                )
                .andExpect(status().isOk());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            ShipmentAuthorities.ROLE_WRITE,
            ShipmentAuthorities.ROLE_ADMIN,
            ShipmentAuthorities.SCOPE_WRITE
    })
    void shouldAllowLifecycleAction(String authority)
            throws Exception {

        shipment.prepareForDispatch();

        when(lifecycleService.executeAction(
                tenantId,
                shipment.getId(),
                ShipmentAction.PREPARE
        )).thenReturn(shipment);

        mockMvc.perform(
                        post(BASE + "/" + shipment.getId() + "/actions")
                                .with(authorized(authority))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {"action":"PREPARE"}
                                        """)
                )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status")
                        .value("READY_FOR_DISPATCH"));
    }

    @Test
    void shouldRejectReadOnlyLifecycleAction() throws Exception {

        mockMvc.perform(
                        post(BASE + "/" + shipment.getId() + "/actions")
                                .with(authorized(
                                        ShipmentAuthorities.ROLE_READ
                                ))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {"action":"PREPARE"}
                                        """)
                )
                .andExpect(status().isForbidden());

        verifyNoInteractions(service);
    }

    @Test
    void shouldRejectMissingAction() throws Exception {

        mockMvc.perform(
                        post(BASE + "/" + shipment.getId() + "/actions")
                                .with(authorized(
                                        ShipmentAuthorities.ROLE_WRITE
                                ))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{}")
                )
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.action").exists());

        verifyNoInteractions(service);
    }

    @Test
    void shouldRejectUnknownAction() throws Exception {

        mockMvc.perform(
                        post(BASE + "/" + shipment.getId() + "/actions")
                                .with(authorized(
                                        ShipmentAuthorities.ROLE_WRITE
                                ))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {"action":"UNKNOWN"}
                                        """)
                )
                .andExpect(status().isBadRequest());

        verifyNoInteractions(service);
    }

    @Test
    void shouldReturnConflictForInvalidTransition()
            throws Exception {

        when(lifecycleService.executeAction(
                tenantId,
                shipment.getId(),
                ShipmentAction.DELIVER
        )).thenThrow(new IllegalStateException("Invalid state"));

        mockMvc.perform(
                        post(BASE + "/" + shipment.getId() + "/actions")
                                .with(authorized(
                                        ShipmentAuthorities.ROLE_WRITE
                                ))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {"action":"DELIVER"}
                                        """)
                )
                .andExpect(status().isConflict());
    }

    @Test
    void shouldReturnNotFoundForMissingShipmentAction()
            throws Exception {

        when(lifecycleService.executeAction(
                tenantId,
                shipment.getId(),
                ShipmentAction.PREPARE
        )).thenThrow(
                new ShipmentNotFoundException(shipment.getId())
        );

        mockMvc.perform(
                        post(BASE + "/" + shipment.getId() + "/actions")
                                .with(authorized(
                                        ShipmentAuthorities.ROLE_WRITE
                                ))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {"action":"PREPARE"}
                                        """)
                )
                .andExpect(status().isNotFound());
    }

    @Test
    void shouldReturnConflictForConcurrentModification()
            throws Exception {

        when(lifecycleService.executeAction(
                tenantId,
                shipment.getId(),
                ShipmentAction.PREPARE
        )).thenThrow(
                new OptimisticLockingFailureException("Stale version")
        );

        mockMvc.perform(
                        post(BASE + "/" + shipment.getId() + "/actions")
                                .with(authorized(
                                        ShipmentAuthorities.ROLE_WRITE
                                ))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {"action":"PREPARE"}
                                        """)
                )
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title")
                        .value("Concurrent Modification Conflict"));
    }

    @Test
    void shouldNotExposeDatabaseErrorDetails() throws Exception {

        when(lifecycleService.executeAction(
                tenantId,
                shipment.getId(),
                ShipmentAction.PREPARE
        )).thenThrow(
                new DataIntegrityViolationException(
                        "Internal SQL database details"
                )
        );

        mockMvc.perform(
                        post(BASE + "/" + shipment.getId() + "/actions")
                                .with(authorized(
                                        ShipmentAuthorities.ROLE_WRITE
                                ))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {"action":"PREPARE"}
                                        """)
                )
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail")
                        .value("Shipment operation conflicts with stored data"));
    }

    @Test
    void shouldIgnoreForgedTenantHeader() throws Exception {

        when(service.getShipments(tenantId))
                .thenReturn(List.of());

        mockMvc.perform(
                        get(BASE)
                                .header(
                                        "X-Tenant-Id",
                                        UUID.randomUUID().toString()
                                )
                                .with(authorized(
                                        ShipmentAuthorities.ROLE_READ
                                ))
                )
                .andExpect(status().isOk());

        verify(service).getShipments(tenantId);
    }

    @Test
    void shouldRejectMissingTenantClaim() throws Exception {

        mockMvc.perform(
                        get(BASE).with(
                                jwt().authorities(
                                        new SimpleGrantedAuthority(
                                                ShipmentAuthorities.ROLE_READ
                                        )
                                )
                        )
                )
                .andExpect(status().isForbidden());

        verifyNoInteractions(service);
    }

    @Test
    void shouldRejectMalformedTenantClaim() throws Exception {

        mockMvc.perform(
                        get(BASE).with(
                                jwt()
                                        .jwt(token ->
                                                token.claim("tid", "invalid")
                                        )
                                        .authorities(
                                                new SimpleGrantedAuthority(
                                                        ShipmentAuthorities.ROLE_READ
                                                )
                                        )
                        )
                )
                .andExpect(status().isForbidden());

        verifyNoInteractions(service);
    }

    @Test
    void shouldRejectDirectShipmentCreation() throws Exception {

        mockMvc.perform(
                        post(BASE)
                                .with(authorized(
                                        ShipmentAuthorities.ROLE_ADMIN
                                ))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{}")
                )
                .andExpect(status().isForbidden());

        verifyNoInteractions(service);
    }

    @Test
    void shouldRejectDeleteOperation() throws Exception {

        mockMvc.perform(
                        delete(BASE + "/" + shipment.getId())
                                .with(authorized(
                                        ShipmentAuthorities.ROLE_ADMIN
                                ))
                )
                .andExpect(status().isForbidden());

        verifyNoInteractions(service);
    }

    @Test
    void shouldRejectUnauthorizedMetricsAccess() throws Exception {

        mockMvc.perform(get("/actuator/prometheus"))
                .andExpect(status().isUnauthorized());
    }
}
