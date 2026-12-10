package com.euroflow.inventory.infrastructure.security;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(
        controllers = MetricsSecurityConfigurationTest.TestController.class
)
@Import({MetricsSecurityConfiguration.class, MetricsSecurityConfigurationTest.TestController.class})
@ActiveProfiles("observability")
class MetricsSecurityConfigurationTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void permitsUnauthenticatedPrometheusScraping() throws Exception {
        mockMvc.perform(get("/actuator/prometheus"))
                .andExpect(status().isOk());
    }

    @Test
    void deniesPrometheusPostRequests() throws Exception {
        mockMvc.perform(post("/actuator/prometheus"))
                .andExpect(status().isForbidden());
    }

    @RestController
    public static class TestController {

        @GetMapping("/actuator/prometheus")
        String metrics() {
            return "test_metric 1";
        }

        @PostMapping("/actuator/prometheus")
        String write() {
            return "not permitted";
        }
    }
}
