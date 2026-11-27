package ee.revkassa.infrastructure.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * B21: behind the Cloudflare Tunnel every request reaches the app from cloudflared on 127.0.0.1. With the production
 * settings (copied here from application-prod.properties) the app takes the visitor's IP from CF-Connecting-IP, so
 * the login lockout counts per visitor, not for everyone at once. Real HTTP through Tomcat: MockMvc skips its valves.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "server.forward-headers-strategy=native",
        "server.tomcat.remoteip.remote-ip-header=CF-Connecting-IP",
        "server.tomcat.remoteip.protocol-header=X-Forwarded-Proto",
        "server.tomcat.remoteip.internal-proxies=127\\.0\\.0\\.1|0:0:0:0:0:0:0:1"
})
class RemoteIpTrustedTunnelTest {

    @LocalServerPort
    private int port;

    @Test
    void headerFromTheTunnel_givesTheVisitorsIp() throws Exception {
        assertThat(remoteAddr(port, "198.51.100.23")).isEqualTo("198.51.100.23");
        assertThat(remoteAddr(port, "203.0.113.7")).isEqualTo("203.0.113.7");
    }

    @Test
    void withoutHeader_theConnectionsOwnAddress() throws Exception {
        assertThat(remoteAddr(port, null)).isEqualTo("127.0.0.1");
    }

    static String remoteAddr(int port, String cfConnectingIp) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/test/remote-addr"));
        if (cfConnectingIp != null) {
            request.header("CF-Connecting-IP", cfConnectingIp);
        }
        try (HttpClient client = HttpClient.newHttpClient()) {
            return client.send(request.build(), HttpResponse.BodyHandlers.ofString()).body();
        }
    }
}
