package top.ruilink.inkwash.security.guard;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import top.ruilink.inkwash.security.oauth2.QrLoginProperties;

/**
 * QR login origin allowlist unit tests.
 *
 * @author Dyllon
 * @since 0.5.1
 */
@DisplayName("二维码登录 origin 白名单单元测试")
class OriginCheckServiceTest {

    private OriginCheckService service;

    @BeforeEach
    void setUp() {
        QrLoginProperties qrLoginProperties = new QrLoginProperties();
        qrLoginProperties.setWebUrl("http://localhost:3001/qr-login");
        qrLoginProperties.setAllowedOrigins("http://192.168.1.10:3001, https://qr.example.com");
        CorsProperties corsProperties = new CorsProperties();
        corsProperties.setAllowedOrigin("https://admin.example.com");
        service = new OriginCheckService(qrLoginProperties, corsProperties);
    }

    @Test
    @DisplayName("webUrl 自身来源默认在白名单")
    void webUrlBaseOriginAllowed() {
        assertTrue(service.isOriginAllowed("http://localhost:3001"));
        assertTrue(service.isOriginAllowed("http://localhost:3001/"));
    }

    @Test
    @DisplayName("allowedOrigins 与 CORS 白名单来源被允许")
    void configuredOriginsAllowed() {
        assertTrue(service.isOriginAllowed("http://192.168.1.10:3001"));
        assertTrue(service.isOriginAllowed("https://qr.example.com"));
        assertTrue(service.isOriginAllowed("https://admin.example.com"));
    }

    @Test
    @DisplayName("非白名单来源被拒绝")
    void outOfAllowlistRejected() {
        assertFalse(service.isOriginAllowed("https://evil.example.com"));
        assertFalse(service.isOriginAllowed("http://localhost:9999"));
        assertFalse(service.isOriginAllowed("http://localhost:3001.evil.example.com"));
    }

    @Test
    @DisplayName("空/异常来源被拒绝")
    void blankOrMalformedRejected() {
        assertFalse(service.isOriginAllowed(null));
        assertFalse(service.isOriginAllowed(""));
        assertFalse(service.isOriginAllowed("   "));
        assertFalse(service.isOriginAllowed("javascript:alert(1)"));
    }

    @Test
    @DisplayName("通配符不参与匹配")
    void wildcardNeverAllowed() {
        QrLoginProperties qrLoginProperties = new QrLoginProperties();
        qrLoginProperties.setWebUrl("http://localhost:3001/qr-login");
        qrLoginProperties.setAllowedOrigins("https://*.example.com");
        service = new OriginCheckService(qrLoginProperties, new CorsProperties());

        assertFalse(service.isOriginAllowed("https://a.example.com"));
    }

    @Test
    @DisplayName("来源携带路径不被视为同源")
    void originWithPathRejected() {
        assertFalse(service.isOriginAllowed("http://localhost:3001/foo"));
    }
}
