package ee.revkassa.infrastructure.config;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * B21: the whole app starts with application-prod.properties (here against the dev database, with made-up SMTP
 * settings; no mail is sent) and exposes only what production should.
 */
@SpringBootTest(properties = {
        "SPRING_DATASOURCE_PASSWORD=revkassa",
        "revkassa.app-url=https://kassa.example.ee",
        "spring.mail.host=smtp.example.ee",
        "spring.mail.username=kassa@example.ee",
        "spring.mail.password=test-only",
        "revkassa.mail.from=RevKassa <kassa@example.ee>"
})
@AutoConfigureMockMvc
@ActiveProfiles("prod")
class ProductionProfileTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void healthIsUp_withoutDetails() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.components").doesNotExist());
    }

    @Test
    void otherActuatorEndpoints_areNotExposed() throws Exception {
        for (String path : new String[]{"/actuator/env", "/actuator/info", "/actuator/beans", "/actuator/metrics"}) {
            mockMvc.perform(get(path)).andExpect(status().isNotFound());
        }
    }

    @Test
    void apiDocsAndSwaggerUi_areOff() throws Exception {
        mockMvc.perform(get("/v3/api-docs")).andExpect(status().isNotFound());
        mockMvc.perform(get("/swagger-ui/index.html")).andExpect(status().isNotFound());
    }

    @Test
    void csrfCookie_isSecure() throws Exception {
        mockMvc.perform(get("/api/auth/device"))
                .andExpect(cookie().exists("XSRF-TOKEN"))
                .andExpect(cookie().secure("XSRF-TOKEN", true));
    }
}
