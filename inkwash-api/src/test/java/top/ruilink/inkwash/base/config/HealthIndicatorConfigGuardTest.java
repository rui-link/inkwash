package top.ruilink.inkwash.base.config;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.ClassPathResource;

/**
 * Actuator 健康指示器守卫：dev 不依赖 Redis 与真实 SMTP，prod 才把实际使用的
 * Redis 纳入健康检查。避免未使用的外部服务把 /actuator/health 拉成 DOWN。
 */
@DisplayName("Actuator 健康指示器守卫")
class HealthIndicatorConfigGuardTest {

    private static String value(String resourceName, String key) throws IOException {
        List<PropertySource<?>> sources = new YamlPropertySourceLoader().load(resourceName,
            new ClassPathResource(resourceName));
        for (PropertySource<?> source : sources) {
            Object value = source.getProperty(key);
            if (value != null) {
                return String.valueOf(value);
            }
        }
        return null;
    }

    @Test
    @DisplayName("SMTP 是辅助通道，不把邮件凭据状态计入整体健康")
    void mailHealthDisabled() throws IOException {
        assertEquals("false", value("application.yaml", "management.health.mail.enabled"));
    }

    @Test
    @DisplayName("dev 使用 Caffeine，不把未使用的 Redis 计入健康")
    void devRedisHealthDisabled() throws IOException {
        assertEquals("false", value("application-dev.yaml", "management.health.redis.enabled"));
    }

    @Test
    @DisplayName("prod 使用 Redis 缓存，健康检查保留")
    void prodRedisHealthEnabled() throws IOException {
        assertEquals("true", value("application-prod.yaml", "management.health.redis.enabled"));
    }
}
