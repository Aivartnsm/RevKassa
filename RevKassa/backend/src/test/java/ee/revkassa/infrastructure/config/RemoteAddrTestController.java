package ee.revkassa.infrastructure.config;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Test only: the client address the app sees (what login lockout and logs use).
 */
@RestController
public class RemoteAddrTestController {

    @GetMapping("/test/remote-addr")
    public String remoteAddr(HttpServletRequest request) {
        return request.getRemoteAddr();
    }
}
