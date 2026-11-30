package ee.revkassa.infrastructure.config;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.forwardedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The built app is in the jar's static/ folder; the test classpath has a small stand-in (src/test/resources/static).
 */
@SpringBootTest
@AutoConfigureMockMvc
class FrontendConfigTest {

    private static final String INDEX_MARKER = "frontend-test-index";

    @Autowired
    private MockMvc mockMvc;

    // "/" is Spring Boot's welcome page: it forwards to index.html (a real server follows the forward, MockMvc
    // only records it). The jar check in docs/tootmine covers the whole round trip.
    @Test
    void root_forwardsToIndexHtml() throws Exception {
        mockMvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(forwardedUrl("index.html"));
    }

    @Test
    void deepLinks_serveIndexHtmlSoTheVueRouterShowsThePage() throws Exception {
        for (String route : new String[]{"/account", "/admin/members", "/admin/events/12", "/set-password"}) {
            mockMvc.perform(get(route))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString(INDEX_MARKER)))
                    .andExpect(header().string("Cache-Control", containsString("no-cache")));
        }
    }

    @Test
    void builtAsset_isServedWithLongCache() throws Exception {
        mockMvc.perform(get("/assets/app-abc123.js"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("asset")))
                .andExpect(header().string("Cache-Control", containsString("max-age=31536000")))
                .andExpect(header().string("Cache-Control", containsString("immutable")));
    }

    @Test
    void missingFile_is404NotIndexHtml() throws Exception {
        mockMvc.perform(get("/assets/missing-123.js"))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/favicon-missing.png"))
                .andExpect(status().isNotFound());
    }

    @Test
    void unknownApiPath_neverGetsIndexHtml() throws Exception {
        mockMvc.perform(get("/api/auth/no-such-endpoint"))
                .andExpect(status().is4xxClientError())
                .andExpect(content().string(not(containsString(INDEX_MARKER))));
    }

    @Test
    void apiStillWorks() throws Exception {
        mockMvc.perform(get("/api/auth/device"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("trusted")));
    }
}
