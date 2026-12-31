package top.ruilink.inkwash.security.license;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import tools.jackson.databind.json.JsonMapper;
import top.ruilink.inkwash.base.service.InMemoryCacheService;
import top.ruilink.inkwash.base.support.i18n.LocaleUtil;

/**
 * License 缓存不得把授权有效期延长 720 分钟（CODE-REVIEW #7）。
 */
@DisplayName("LicenseInterceptor 缓存受授权到期时间约束")
class LicenseInterceptorExpirationCacheTest {

    static {
        var source = new ResourceBundleMessageSource();
        source.setBasename("i18n/messages");
        source.setDefaultEncoding("UTF-8");
        new LocaleUtil(source);
    }

    private final LicenseValidator validator = mock(LicenseValidator.class);
    private final TierService tierService = mock(TierService.class);
    private final LicenseProperties config = new LicenseProperties();
    private final InMemoryCacheService cacheService = new InMemoryCacheService();
    private final LicenseInterceptor interceptor = new LicenseInterceptor(validator, tierService, config,
        JsonMapper.builder().build(), cacheService);

    {
        interceptor.init();
    }

    private String sigKey() {
        return "license_sig:" + HardwareFingerprinter.machineCode();
    }

    private String tierKey() {
        return "license_tier:" + HardwareFingerprinter.machineCode() + ":system";
    }

    private MockHttpServletResponse dispatch() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/system/users");
        MockHttpServletResponse response = new MockHttpServletResponse();
        interceptor.preHandle(request, response, new Object());
        return response;
    }

    private static LicenseData licenseData(LocalDateTime expirationDate) {
        return new LicenseData("Inkwash", "Holder", "h@example.com", LocalDateTime.now().minusDays(1),
            expirationDate, null, LicenseData.LicenseType.TRIAL, 10, "trial", null, List.of("system"), 1);
    }

    private static LicenseValidator.LicenseVerifyResult valid(LocalDateTime expirationDate) {
        return LicenseValidator.LicenseVerifyResult.builder().success(true)
            .status(LicenseValidator.VerifyStatus.VALID).message("License is valid")
            .licenseData(licenseData(expirationDate)).build();
    }

    @Test
    @DisplayName("缓存 TTL 不超过 license 剩余有效期，且缓存命中不重复验签")
    void cacheTtlIsCappedByExpiration() throws Exception {
        LocalDateTime expiration = LocalDateTime.now().plusMinutes(10);
        when(validator.getConfiguredLicense()).thenReturn("license");
        when(validator.verify(anyString(), anyString())).thenReturn(valid(expiration));
        when(tierService.checkAccess(any(), anyString())).thenReturn(new TierService.TierCheckResult(
            true, false, 1, 10, "trial", List.of("system")));

        assertTrue(interceptor.preHandle(new MockHttpServletRequest("POST", "/api/system/users"),
            new MockHttpServletResponse(), new Object()));
        Duration sigTtl = cacheService.expiryOf(sigKey());
        Duration tierTtl = cacheService.expiryOf(tierKey());

        assertTrue(sigTtl.compareTo(Duration.ofMinutes(10)) <= 0 && sigTtl.compareTo(Duration.ofMinutes(9)) > 0,
            "signature cache TTL must be capped by remaining validity, got: " + sigTtl);
        assertTrue(tierTtl.compareTo(Duration.ofMinutes(10)) <= 0 && tierTtl.compareTo(Duration.ofMinutes(9)) > 0,
            "tier cache TTL must be capped by remaining validity, got: " + tierTtl);

        assertTrue(interceptor.preHandle(new MockHttpServletRequest("POST", "/api/system/users"),
            new MockHttpServletResponse(), new Object()));
        verify(validator, times(1)).verify(anyString(), anyString());
    }

    @Test
    @DisplayName("永久授权（无到期日）沿用配置的完整缓存 TTL")
    void permanentLicenseUsesConfiguredTtl() throws Exception {
        when(validator.getConfiguredLicense()).thenReturn("license");
        when(validator.verify(anyString(), anyString())).thenReturn(valid(null));
        when(tierService.checkAccess(any(), anyString())).thenReturn(new TierService.TierCheckResult(
            true, false, 1, 10, "trial", List.of("system")));

        assertTrue(interceptor.preHandle(new MockHttpServletRequest("POST", "/api/system/users"),
            new MockHttpServletResponse(), new Object()));

        assertEquals(Duration.ofMinutes(720), cacheService.expiryOf(sigKey()));
    }

    @Test
    @DisplayName("缓存命中时也检查到期：已过期的缓存条目不得放行")
    void expiredSignatureCacheNeverAuthorizes() throws Exception {
        cacheService.putEntry(sigKey(),
            new LicenseInterceptor.SignatureCache("VALID", LocalDateTime.now().minusSeconds(10)),
            Duration.ofMinutes(10));
        cacheService.putEntry(tierKey(), "cached-tier", Duration.ofMinutes(10));
        when(validator.getConfiguredLicense()).thenReturn("license");
        when(validator.verify(anyString(), anyString())).thenReturn(
            LicenseValidator.LicenseVerifyResult.error("License expired", LicenseValidator.VerifyStatus.EXPIRED));

        MockHttpServletResponse response = dispatch();

        assertEquals(403, response.getStatus());
        assertTrue(response.getContentAsString().contains("\"EXPIRED\""),
            "response status property must be EXPIRED: " + response.getContentAsString());
        assertFalse(interceptor.signatureCached(), "expired cache entry must be evicted");
        verify(validator, times(1)).verify(anyString(), anyString());
    }
}
