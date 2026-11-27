package ee.revkassa.infrastructure.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * B21: the header is only believed from a trusted proxy. Here the trusted proxy is some other address, so this
 * test's requests (from 127.0.0.1) are like a visitor sending a forged CF-Connecting-IP: it is ignored.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "server.forward-headers-strategy=native",
        "server.tomcat.remoteip.remote-ip-header=CF-Connecting-IP",
        "server.tomcat.remoteip.internal-proxies=10\\.99\\.99\\.99"
})
class RemoteIpUntrustedSenderTest {

    @LocalServerPort
    private int port;

    @Test
    void forgedHeader_isIgnored() throws Exception {
        assertThat(RemoteIpTrustedTunnelTest.remoteAddr(port, "198.51.100.23")).isEqualTo("127.0.0.1");
    }
}
