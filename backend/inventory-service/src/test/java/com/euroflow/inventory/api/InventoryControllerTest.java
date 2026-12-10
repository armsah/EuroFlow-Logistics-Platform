package com.euroflow.inventory.api;

import com.euroflow.inventory.application.CreateInventoryItemCommand;
import com.euroflow.inventory.application.DuplicateInventoryItemException;
import com.euroflow.inventory.application.InventoryItemNotFoundException;
import com.euroflow.inventory.application.InventoryService;

import com.euroflow.inventory.domain.InventoryItem;

import com.euroflow.inventory.infrastructure.InventorySecurityConfiguration;
import com.euroflow.inventory.infrastructure.security.InventoryAuthorities;
import com.euroflow.inventory.infrastructure.security.InventoryJwtAuthenticationConverter;
import com.euroflow.inventory.infrastructure.security.InventoryTenantResolver;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Optional;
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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;

@WebMvcTest(InventoryController.class)
@Import({
        InventorySecurityConfiguration.class,
        InventoryJwtAuthenticationConverter.class,
        InventoryTenantResolver.class,
        InventoryExceptionHandler.class
})
class InventoryControllerTest {

    private static final String BASE =
            "/api/v1/inventory";

    private static final String CREATE_BODY = """
            {
                "sku": "SKU-001",
                "initialQuantity": 100
            }
            """;

    private static final String REPLENISH_BODY = """
            {
                "sku": "SKU-001",
                "quantity": 50
            }
            """;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private InventoryService service;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    private UUID tenantId;
    private InventoryItem item;

    @BeforeEach
    void setUp() {

        tenantId = UUID.randomUUID();

        item = new InventoryItem(
                tenantId,
                "SKU-001",
                100
        );
    }

    @Test
    void shouldRejectUnauthenticatedRequest() throws Exception {

        mockMvc.perform(get(BASE))
                .andExpect(status().isUnauthorized());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "ROLE_Inventory.Read",
            "ROLE_Inventory.Admin",
            "SCOPE_Inventory.Read.Delegated"
    })
    void shouldAllowAuthorizedRead(String authority)
            throws Exception {

        when(service.getItems(tenantId))
                .thenReturn(List.of(item));

        mockMvc.perform(
                        get(BASE)
                                .with(token(authority))
                )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].sku")
                        .value("SKU-001"))
                .andExpect(jsonPath("$[0].availableQuantity")
                        .value(100))
                .andExpect(jsonPath("$[0].tenantId")
                        .doesNotExist());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "ROLE_Inventory.Write",
            "ROLE_Orders.Admin",
            "ROLE_Orders.Read",
            "SCOPE_Inventory.Write.Delegated"
    })
    void shouldRejectUnauthorizedRead(String authority)
            throws Exception {

        mockMvc.perform(
                        get(BASE)
                                .with(token(authority))
                )
                .andExpect(status().isForbidden());

        verifyNoInteractions(service);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "ROLE_Inventory.Write",
            "ROLE_Inventory.Admin",
            "SCOPE_Inventory.Write.Delegated"
    })
    void shouldAllowAuthorizedCreation(String authority)
            throws Exception {

        when(service.createItem(any()))
                .thenReturn(item);

        mockMvc.perform(
                        post(BASE)
                                .with(token(authority))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(CREATE_BODY)
                )
                .andExpect(status().isCreated())
                .andExpect(header().string(
                        "Location",
                        BASE + "/" + item.getId()
                ))
                .andExpect(jsonPath("$.sku")
                        .value("SKU-001"));

        verify(service).createItem(
                new CreateInventoryItemCommand(
                        tenantId,
                        "SKU-001",
                        100
                )
        );
    }

    @Test
    void shouldRejectReaderCreatingInventory()
            throws Exception {

        mockMvc.perform(
                        post(BASE)
                                .with(token(
                                        InventoryAuthorities.ROLE_READ
                                ))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(CREATE_BODY)
                )
                .andExpect(status().isForbidden());

        verifyNoInteractions(service);
    }

    @Test
    void shouldRetrieveInventoryById() throws Exception {

        when(service.getItem(tenantId, item.getId()))
                .thenReturn(Optional.of(item));

        mockMvc.perform(
                        get(BASE + "/" + item.getId())
                                .with(token(
                                        InventoryAuthorities.ROLE_READ
                                ))
                )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id")
                        .value(item.getId().toString()));
    }

    @Test
    void shouldRejectCrossTenantInventoryAccess()
            throws Exception {

        UUID otherTenant = UUID.randomUUID();

        when(service.getItem(otherTenant, item.getId()))
                .thenReturn(Optional.empty());

        mockMvc.perform(
                        get(BASE + "/" + item.getId())
                                .with(
                                        jwt()
                                                .jwt(builder ->
                                                        builder.claim(
                                                                "tid",
                                                                otherTenant.toString()
                                                        )
                                                )
                                                .authorities(
                                                        new SimpleGrantedAuthority(
                                                                InventoryAuthorities.ROLE_READ
                                                        )
                                                )
                                )
                )
                .andExpect(status().isNotFound());

        verify(service).getItem(
                otherTenant,
                item.getId()
        );
    }

    @Test
    void shouldIgnoreForgedTenantHeader()
            throws Exception {

        when(service.getItems(tenantId))
                .thenReturn(List.of(item));

        mockMvc.perform(
                        get(BASE)
                                .header(
                                        "X-Tenant-Id",
                                        UUID.randomUUID().toString()
                                )
                                .with(token(
                                        InventoryAuthorities.ROLE_READ
                                ))
                )
                .andExpect(status().isOk());

        verify(service).getItems(tenantId);
    }

    @Test
    void shouldIgnoreForgedTenantHeaderOnCreation()
            throws Exception {

        when(service.createItem(any()))
                .thenReturn(item);

        mockMvc.perform(
                        post(BASE)
                                .header(
                                        "X-Tenant-Id",
                                        UUID.randomUUID().toString()
                                )
                                .with(token(
                                        InventoryAuthorities.ROLE_WRITE
                                ))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(CREATE_BODY)
                )
                .andExpect(status().isCreated());

        verify(service).createItem(
                new CreateInventoryItemCommand(
                        tenantId,
                        "SKU-001",
                        100
                )
        );
    }

    @Test
    void shouldRejectMissingTenantClaim()
            throws Exception {

        mockMvc.perform(
                        get(BASE)
                                .with(
                                        jwt().authorities(
                                                new SimpleGrantedAuthority(
                                                        InventoryAuthorities.ROLE_READ
                                                )
                                        )
                                )
                )
                .andExpect(status().isForbidden());

        verifyNoInteractions(service);
    }

    @Test
    void shouldRejectMalformedTenantClaim()
            throws Exception {

        mockMvc.perform(
                        get(BASE)
                                .with(
                                        jwt()
                                                .jwt(builder ->
                                                        builder.claim(
                                                                "tid",
                                                                "invalid"
                                                        )
                                                )
                                                .authorities(
                                                        new SimpleGrantedAuthority(
                                                                InventoryAuthorities.ROLE_READ
                                                        )
                                                )
                                )
                )
                .andExpect(status().isForbidden());

        verifyNoInteractions(service);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"sku\":\"\",\"initialQuantity\":100}",
            "{\"sku\":\" \",\"initialQuantity\":100}",
            "{\"initialQuantity\":100}",
            "{\"sku\":\"SKU-001\",\"initialQuantity\":-1}",
            "{\"sku\":\"SKU-001\"}",
            "{\"sku\":\"SKU-001\",\"initialQuantity\":null}"
    })
    void shouldRejectInvalidCreationRequest(String body)
            throws Exception {

        mockMvc.perform(
                        post(BASE)
                                .with(token(
                                        InventoryAuthorities.ROLE_WRITE
                                ))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(body)
                )
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title")
                        .value("Validation Error"));

        verifyNoInteractions(service);
    }

    @Test
    void shouldRejectOversizedSku() throws Exception {

        String body = """
                {
                    "sku": "%s",
                    "initialQuantity": 100
                }
                """.formatted("A".repeat(101));

        mockMvc.perform(
                        post(BASE)
                                .with(token(
                                        InventoryAuthorities.ROLE_WRITE
                                ))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(body)
                )
                .andExpect(status().isBadRequest());

        verifyNoInteractions(service);
    }

    @Test
    void shouldReturnConflictForDuplicateSku()
            throws Exception {

        when(service.createItem(any()))
                .thenThrow(
                        new DuplicateInventoryItemException(
                                "SKU-001"
                        )
                );

        mockMvc.perform(
                        post(BASE)
                                .with(token(
                                        InventoryAuthorities.ROLE_WRITE
                                ))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(CREATE_BODY)
                )
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title")
                        .value("Duplicate Inventory Item"));
    }

    @Test
    void shouldHandleDatabaseConstraintViolation()
            throws Exception {

        when(service.createItem(any()))
                .thenThrow(
                        new DataIntegrityViolationException(
                                "Internal database details"
                        )
                );

        mockMvc.perform(
                        post(BASE)
                                .with(token(
                                        InventoryAuthorities.ROLE_WRITE
                                ))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(CREATE_BODY)
                )
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title")
                        .value("Inventory Data Conflict"))
                .andExpect(jsonPath("$.detail")
                        .value(
                                "The operation violates an inventory data constraint"
                        ));
    }

    @Test
    void shouldReplenishInventory() throws Exception {

        item.replenish(50);

        when(service.replenish(
                tenantId,
                "SKU-001",
                50
        )).thenReturn(item);

        mockMvc.perform(
                        post(BASE + "/replenishments")
                                .with(token(
                                        InventoryAuthorities.ROLE_WRITE
                                ))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(REPLENISH_BODY)
                )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalQuantity")
                        .value(150))
                .andExpect(jsonPath("$.availableQuantity")
                        .value(150));

        verify(service).replenish(
                tenantId,
                "SKU-001",
                50
        );
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"sku\":\"SKU-001\",\"quantity\":0}",
            "{\"sku\":\"SKU-001\",\"quantity\":-1}",
            "{\"sku\":\"SKU-001\"}",
            "{\"sku\":\"\",\"quantity\":50}"
    })
    void shouldRejectInvalidReplenishment(String body)
            throws Exception {

        mockMvc.perform(
                        post(BASE + "/replenishments")
                                .with(token(
                                        InventoryAuthorities.ROLE_WRITE
                                ))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(body)
                )
                .andExpect(status().isBadRequest());

        verifyNoInteractions(service);
    }

    @Test
    void shouldReturnNotFoundForMissingInventory()
            throws Exception {

        when(service.replenish(
                tenantId,
                "SKU-001",
                50
        )).thenThrow(
                new InventoryItemNotFoundException(
                        "SKU-001"
                )
        );

        mockMvc.perform(
                        post(BASE + "/replenishments")
                                .with(token(
                                        InventoryAuthorities.ROLE_WRITE
                                ))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(REPLENISH_BODY)
                )
                .andExpect(status().isNotFound());
    }

    @Test
    void shouldReturnConflictForConcurrentModification()
            throws Exception {

        when(service.replenish(
                tenantId,
                "SKU-001",
                50
        )).thenThrow(
                new OptimisticLockingFailureException(
                        "Concurrent update"
                )
        );

        mockMvc.perform(
                        post(BASE + "/replenishments")
                                .with(token(
                                        InventoryAuthorities.ROLE_WRITE
                                ))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(REPLENISH_BODY)
                )
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title")
                        .value("Concurrent Modification Conflict"));
    }

    @Test
    void shouldDenyUnsupportedDeleteOperation()
            throws Exception {

        mockMvc.perform(
                        delete(BASE + "/" + item.getId())
                                .with(token(
                                        InventoryAuthorities.ROLE_ADMIN
                                ))
                )
                .andExpect(status().isForbidden());
    }

    @Test
    void shouldDenyUnauthorizedMetricsAccess()
            throws Exception {

        mockMvc.perform(
                        get("/actuator/prometheus")
                                .with(token(
                                        InventoryAuthorities.ROLE_ADMIN
                                ))
                )
                .andExpect(status().isForbidden());
    }

    private JwtRequestPostProcessor token(String authority) {

        return jwt()
                .jwt(builder ->
                        builder.claim(
                                "tid",
                                tenantId.toString()
                        )
                )
                .authorities(
                        new SimpleGrantedAuthority(authority)
                );
    }
}
