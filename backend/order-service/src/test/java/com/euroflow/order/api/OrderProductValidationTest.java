package com.euroflow.order.api;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.euroflow.order.application.CreateOrderCommand;
import com.euroflow.order.application.OrderService;
import com.euroflow.order.domain.Order;
import com.euroflow.order.infrastructure.security.LocalSecurityConfiguration;

@WebMvcTest(OrderController.class)
@ActiveProfiles("local")
@Import({
        GlobalExceptionHandler.class,
        LocalSecurityConfiguration.class
})
class OrderProductValidationTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private OrderService orderService;

    private final UUID tenantId = UUID.randomUUID();

    @Test
    void shouldAcceptValidProductDetails()
            throws Exception {

        when(orderService.createOrder(any()))
                .thenReturn(
                        new Order(
                                tenantId,
                                "REF",
                                "SKU",
                                10
                        )
                );

        mockMvc.perform(
                post("/api/v1/orders")
                        .header("X-Tenant-Id", tenantId)
                        .contentType("application/json")
                        .content("""
                                {
                                    "customerReference": "REF",
                                    "sku": "SKU",
                                    "quantity": 10
                                }
                                """)
        )
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.sku").value("SKU"))
                .andExpect(jsonPath("$.quantity").value(10));

        verify(orderService).createOrder(
                new CreateOrderCommand(
                        tenantId, "REF", "SKU", 10)
        );
    }

    @ParameterizedTest
    @ValueSource(strings = {
            """
            {"customerReference":"REF","sku":"SKU"}
            """,
            """
            {"customerReference":"REF","quantity":10}
            """,
            """
            {"customerReference":"REF","sku":"SKU","quantity":0}
            """,
            """
            {"customerReference":"REF","sku":"SKU","quantity":-1}
            """,
            """
            {"customerReference":"REF","sku":"","quantity":10}
            """,
            """
            {"customerReference":"REF","sku":"   ","quantity":10}
            """
    })
    void shouldRejectInvalidProductDetails(String json)
            throws Exception {

        mockMvc.perform(
                post("/api/v1/orders")
                        .header("X-Tenant-Id", tenantId)
                        .contentType("application/json")
                        .content(json)
        )
                .andExpect(status().isBadRequest());

        verifyNoInteractions(orderService);
    }

    @Test
    void shouldRejectOversizedSku() throws Exception {

        String json = """
                {
                    "customerReference": "REF",
                    "sku": "%s",
                    "quantity": 10
                }
                """.formatted("X".repeat(101));

        mockMvc.perform(
                post("/api/v1/orders")
                        .header("X-Tenant-Id", tenantId)
                        .contentType("application/json")
                        .content(json)
        )
                .andExpect(status().isBadRequest());

        verifyNoInteractions(orderService);
    }
}
