package top.ruilink.inkwash.security.guard;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import tools.jackson.databind.json.JsonMapper;
import top.ruilink.inkwash.base.web.ClientInfoUtil;

/**
 * 认证端点 HTTP 层限流：超出配额返回 429 + Retry-After，
 * GET 请求不受影响。
 */
@DisplayName("AuthRateLimitFilter 429 语义")
class AuthRateLimitFilterTest {

    @RestController
    static class DummyAuthController {
        @PostMapping("/api/auth/login")
        public String login() {
            return "ok";
        }

        @GetMapping("/api/auth/qr/code")
        public String qr() {
            return "ok";
        }

        @PostMapping("/api/auth/qr/exchange")
        public String qrExchange() {
            return "ok";
        }

        @PostMapping("/api/auth/sms/code")
        public String sms() {
            return "ok";
        }
    }

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        RateLimitProperties properties = new RateLimitProperties();
        AuthRateLimitFilter filter = new AuthRateLimitFilter(new RateLimiterService(), properties,
            JsonMapper.builder().build());
        mockMvc = MockMvcBuilders.standaloneSetup(new DummyAuthController()).addFilters(filter).build();
    }

    @AfterEach
    void resetTrustedProxies() {
        ClientInfoUtil.setTrustedProxies(Set.of());
    }

    @Test
    @DisplayName("登录端点：同一 IP 第 11 次返回 429 且带 Retry-After")
    void login_beyondQuota_shouldReturn429WithRetryAfter() throws Exception {
        for (int i = 0; i < 10; i++) {
            mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(result -> assertEquals(200, result.getResponse().getStatus()));
        }

        mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content("{}"))
            .andExpect(result -> {
                assertEquals(429, result.getResponse().getStatus());
                assertNotNull(result.getResponse().getHeader("Retry-After"));
                assertTrue(result.getResponse().getContentAsString().contains("error.ratelimit.exceeded"));
            });
    }

    @Test
    @DisplayName("不同 IP 互不影响")
    void differentIp_independentBuckets() throws Exception {
        for (int i = 0; i < 10; i++) {
            mockMvc.perform(post("/api/auth/login").with(request -> {
                request.setRemoteAddr("9.9.9.9");
                return request;
            }).contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(result -> assertEquals(200,
                result.getResponse().getStatus()));
        }
        mockMvc.perform(post("/api/auth/login").with(request -> {
            request.setRemoteAddr("8.8.8.8");
            return request;
        }).contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(result -> assertEquals(200,
            result.getResponse().getStatus()));
    }

    @Test
    @DisplayName("非可信直连请求伪造 X-Real-IP 不能绕过限流")
    void forgedXRealIpWithoutTrustedProxyCannotBypass() throws Exception {
        for (int i = 0; i < 11; i++) {
            final int attempt = i;
            final String spoofedIp = "203.0.113." + i;
            mockMvc.perform(post("/api/auth/login")
                .header("X-Real-IP", spoofedIp)
                .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(result -> assertEquals(attempt < 10 ? 200 : 429, result.getResponse().getStatus()));
        }
    }

    @Test
    @DisplayName("伪造 X-Forwarded-For 首段不能绕过同一可信客户端 IP 的限流")
    void spoofedXffCannotBypassTrustedClientIp() throws Exception {
        ClientInfoUtil.setTrustedProxies(Set.of("10.0.0.10"));
        for (int i = 0; i < 10; i++) {
            final int idx = i;
            mockMvc.perform(post("/api/auth/login")
                .with(request -> {
                    request.setRemoteAddr("10.0.0.10");
                    return request;
                })
                .header("X-Real-IP", "203.0.113.5")
                .header("X-Forwarded-For", "198.51.100." + idx + ", 203.0.113.5")
                .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(result -> assertEquals(200, result.getResponse().getStatus()));
        }
        mockMvc.perform(post("/api/auth/login")
            .with(request -> {
                request.setRemoteAddr("10.0.0.10");
                return request;
            })
            .header("X-Real-IP", "203.0.113.5")
            .header("X-Forwarded-For", "198.51.100.99, 203.0.113.5")
            .contentType(MediaType.APPLICATION_JSON).content("{}"))
            .andExpect(result -> assertEquals(429, result.getResponse().getStatus()));
    }

    @Test
    @DisplayName("二维码端点按 qrIp 配额限流，不使用 codeIp")
    void qrEndpoints_useQrQuota() throws Exception {
        RateLimitProperties properties = new RateLimitProperties();
        properties.getQrIp().setCount(4);
        properties.getQrIp().setDurationSeconds(60);
        MockMvc qrMockMvc = MockMvcBuilders.standaloneSetup(new DummyAuthController())
            .addFilters(new AuthRateLimitFilter(new RateLimiterService(), properties, JsonMapper.builder().build()))
            .build();

        for (int i = 0; i < 2; i++) {
            qrMockMvc.perform(get("/api/auth/qr/code")).andExpect(
                result -> assertEquals(200, result.getResponse().getStatus()));
            qrMockMvc.perform(post("/api/auth/qr/exchange").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(result -> assertEquals(200, result.getResponse().getStatus()));
        }
        qrMockMvc.perform(get("/api/auth/qr/code")).andExpect(
            result -> assertEquals(429, result.getResponse().getStatus()));
    }
}
