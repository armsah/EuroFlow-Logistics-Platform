package com.euroflow.order.api;

import com.euroflow.order.application.CreateOrderCommand;
import com.euroflow.order.application.OrderService;
import com.euroflow.order.domain.Order;
import com.euroflow.order.infrastructure.security.LocalSecurityConfiguration;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.orm.ObjectOptimisticLockingFailureException;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;

@WebMvcTest(OrderController.class)
@Import({
        GlobalExceptionHandler.class,
        LocalSecurityConfiguration.class
})
@ActiveProfiles("local")
class OrderControllerTest {

    private static final String BASE_URL = "/api/v1/orders";
    private static final String TENANT_HEADER = "X-Tenant-Id";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private OrderService orderService;

    private UUID tenantId;
    private Order order;

    @BeforeEach
    void setUp() {
        tenantId = UUID.randomUUID();
        order = new Order(tenantId, "REF-001");
    }

    @Test
    void shouldCreateOrder() throws Exception {

        when(orderService.createOrder(
            new CreateOrderCommand(tenantId, "REF-001")))
            .thenReturn(order);

        mockMvc.perform(post(BASE_URL)
                        .header(TENANT_HEADER, tenantId.toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "customerReference": "REF-001"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(header().string(
                        "Location",BASE_URL + "/" + order.getId()))
                .andExpect(jsonPath("$.id")
                        .value(order.getId().toString()))
                .andExpect(jsonPath("$.customerReference")
                        .value("REF-001"))
                .andExpect(jsonPath("$.status").value("CREATED"))
                .andExpect(jsonPath("$.createdAt").exists())
                .andExpect(jsonPath("$.tenantId").doesNotExist());

        verify(orderService).createOrder(
                new CreateOrderCommand(tenantId, "REF-001"));
    }

    @Test
    void shouldRetrieveOrderById() throws Exception {

        when(orderService.getOrder(order.getId(), tenantId))
                .thenReturn(Optional.of(order));

        mockMvc.perform(get(BASE_URL + "/{id}", order.getId())
                        .header(TENANT_HEADER, tenantId.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id")
                        .value(order.getId().toString()))
                .andExpect(jsonPath("$.status").value("CREATED"));

        verify(orderService).getOrder(order.getId(), tenantId);
    }

    @Test
    void shouldReturnNotFoundForMissingOrder() throws Exception {

        UUID missingId = UUID.randomUUID();

        when(orderService.getOrder(missingId, tenantId))
                    .thenReturn(Optional.empty());

        mockMvc.perform(get(BASE_URL + "/{id}", missingId)
                            .header(TENANT_HEADER, tenantId.toString()))
                    .andExpect(status().isNotFound());
    }

    @Test
    void shouldRetrieveAllTenantOrders() throws Exception {

        when(orderService.getOrders(tenantId))
                    .thenReturn(List.of(order));

        mockMvc.perform(get(BASE_URL)
                            .header(TENANT_HEADER, tenantId.toString()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.length()").value(1))
                    .andExpect(jsonPath("$[0].customerReference")
                            .value("REF-001"));

        verify(orderService).getOrders(tenantId);
    }

    @Test
    void shouldReturnEmptyOrderList() throws Exception {

        when(orderService.getOrders(tenantId))
                    .thenReturn(List.of());

        mockMvc.perform(get(BASE_URL)
                        .header(TENANT_HEADER, tenantId.toString()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void shouldRejectBlankCustomerReference() throws Exception {

        mockMvc.perform(post(BASE_URL)
                        .header(TENANT_HEADER, tenantId.toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "customerReference": " "
                                }
                                """))
                    .andExpect(status().isBadRequest())
                    .andExpect(content().contentTypeCompatibleWith(
                            MediaType.APPLICATION_PROBLEM_JSON))
                    .andExpect(jsonPath("$.title")
                            .value("Validation Error"))
                    .andExpect(jsonPath("$.errors.customerReference")
                            .exists());

        verifyNoInteractions(orderService);
    }

    @Test
    void shouldRejectMissingCustomerReference() throws Exception {

        mockMvc.perform(post(BASE_URL)
                            .header(TENANT_HEADER, tenantId.toString())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors.customerReference")
                            .exists());

        verifyNoInteractions(orderService);
    }

    @Test
    void shouldRejectExcessivelyLongCustomerReference() throws Exception {

        String reference = "A".repeat(101);

        mockMvc.perform(post(BASE_URL)
                        .header(TENANT_HEADER, tenantId.toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "customerReference": "%s"
                                }
                                """.formatted(reference)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors.customerReference")
                        .exists());

            verifyNoInteractions(orderService);
    }

    @Test
    void shouldRejectMissingTenantHeader() throws Exception {

        mockMvc.perform(get(BASE_URL))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(orderService);
    }

    @Test
    void shouldRejectInvalidTenantId() throws Exception {

        mockMvc.perform(get(BASE_URL)
                        .header(TENANT_HEADER, "invalid-uuid"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(orderService);
    }

    @Test
    void shouldRejectInvalidOrderId() throws Exception {

        mockMvc.perform(get(BASE_URL + "/invalid-uuid")
                        .header(TENANT_HEADER, tenantId.toString()))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(orderService);
    }

    @Test
    void shouldReturnNotFoundForOrderOutsideTenantScope() throws Exception {

        UUID anotherTenantId = UUID.randomUUID();

        when(orderService.getOrder(order.getId(), anotherTenantId))
                .thenReturn(Optional.empty());

        mockMvc.perform(get(BASE_URL + "/{id}", order.getId())
                        .header(TENANT_HEADER, anotherTenantId.toString()))
                .andExpect(status().isNotFound());

        verify(orderService).getOrder(order.getId(), anotherTenantId);
    }

    @Test
    void shouldHandleIllegalArgumentException() throws Exception {

        when(orderService.createOrder(any(CreateOrderCommand.class)))
                .thenThrow(new IllegalArgumentException("Internal details"));

        mockMvc.perform(post(BASE_URL)
                        .header(TENANT_HEADER, tenantId.toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "customerReference": "REF-001"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail")
                        .value("Invalid order data"));
    }

    @Test
    void shouldHandleIllegalStateException() throws Exception {

        when(orderService.createOrder(any(CreateOrderCommand.class)))
                .thenThrow(new IllegalStateException("Internal details"));

        mockMvc.perform(post(BASE_URL)
                        .header(TENANT_HEADER, tenantId.toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "customerReference": "REF-001"
                                }
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail")
                        .value("Operation conflicts with the current state"));
    }

    @Test
    void shouldRejectMalformedJson() throws Exception {

        mockMvc.perform(post(BASE_URL)
                        .header(TENANT_HEADER, tenantId.toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{invalid-json"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(orderService);
    }

    @Test
        void shouldReturnConflictForOptimisticLockingFailure()
                throws Exception {

             when(orderService.createOrder(
                      any(CreateOrderCommand.class)
             )).thenThrow(
                      new ObjectOptimisticLockingFailureException(
                              Order.class,
                              UUID.randomUUID()
                      )
             );

             mockMvc.perform(
                     post(BASE_URL)
                              .header(TENANT_HEADER, tenantId.toString())
                              .contentType("application/json")
                              .content("""
                                      {
                                           "customerReference": "CONFLICT-001"
                                      }
                                      """)
             )
             .andExpect(status().isConflict())
             .andExpect(
                     jsonPath("$.title")
                               .value("Concurrent Modification Conflict")
             )
             .andExpect(jsonPath("$.status").value(409));
        }
}
