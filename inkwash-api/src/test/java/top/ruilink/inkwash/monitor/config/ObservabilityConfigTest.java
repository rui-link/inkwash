package top.ruilink.inkwash.monitor.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;

import io.micrometer.prometheusmetrics.PrometheusMeterRegistry;
import org.springframework.boot.micrometer.metrics.test.autoconfigure.AutoConfigureMetrics;

/**
 * 可观测性装配：
 *
 * <ul>
 * <li>application.name 必须设置，Micrometer tag {@code application} 用于
 * Prometheus 多实例聚合。</li>
 * <li>prometheus 依赖在 runtime classpath，{@code /actuator/prometheus} 端点
 * 背后的 {@link PrometheusMeterRegistry} bean 必须存在。</li>
 * </ul>
 */
@SpringBootTest
@AutoConfigureMetrics
@DisplayName("可观测性配置装配")
class ObservabilityConfigTest {

    @Autowired
    private Environment environment;

    @Autowired
    private PrometheusMeterRegistry prometheusMeterRegistry;

    @Test
    @DisplayName("spring.application.name=inkwash-api")
    void applicationName_shouldBeInkwashApi() {
        assertEquals("inkwash-api", environment.getProperty("spring.application.name"));
    }

    @Test
    @DisplayName("PrometheusMeterRegistry bean 存在且 application tag=inkwash-api")
    void prometheusMeterRegistry_shouldExistWithApplicationTag() {
        assertNotNull(prometheusMeterRegistry);
        String applicationTag = prometheusMeterRegistry.counter("observability.smoke").getId()
            .getTag("application");
        assertEquals("inkwash-api", applicationTag,
            () -> "meter 应带 application common tag，实际: " + applicationTag);
        assertNotNull(prometheusMeterRegistry.scrape(), "scrape 输出不应为空");
    }
}
