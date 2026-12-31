package top.ruilink.inkwash;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * Spring Boot application context load smoke test on the default dev profile
 * (H2 in-memory + Caffeine), proving the full wiring boots from a bare clone.
 * Tests that need real external dependencies (MySQL, Redis, SMTP) belong in
 * {@code *IT} classes executed by the Failsafe plugin during
 * {@code mvn verify}.
 *
 * @author Dyllon
 * @since 0.5.1
 */
@SpringBootTest
class InkwashApplicationSpec {

    @Test
    void contextLoads() {
    }
}
