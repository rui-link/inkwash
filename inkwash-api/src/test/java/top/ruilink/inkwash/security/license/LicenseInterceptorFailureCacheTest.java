package top.ruilink.inkwash.security.license;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import top.ruilink.inkwash.base.service.InMemoryCacheService;

import tools.jackson.databind.json.JsonMapper;

/**
 * License 失败结果不得进入 720 分钟负缓存。
 *
 * <p>失败被缓存意味着一次 IO 抖动 / 暂时缺失的 license.dat 会导致所有受保护接口
 * 长时间 403 且改配置无法自愈。修复后只有验证成功的结果才允许缓存。</p>
 */
@DisplayName("LicenseInterceptor 失败不写负缓存")
class LicenseInterceptorFailureCacheTest {

    private final LicenseValidator validator = mock(LicenseValidator.class);
    private final TierService tierService = mock(TierService.class);
    private final LicenseProperties config = new LicenseProperties();
    private final InMemoryCacheService cacheService = new InMemoryCacheService();
    private final LicenseInterceptor interceptor = new LicenseInterceptor(validator, tierService, config,
        JsonMapper.builder().build(), cacheService);

    {
        interceptor.init();
    }

    private MockHttpServletResponse dispatch() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/system/users");
        MockHttpServletResponse response = new MockHttpServletResponse();
        interceptor.preHandle(request, response, new Object());
        return response;
    }

    @Test
    @DisplayName("license 缺失：两次请求均 403 且缓存保持为空")
    void preHandle_whenLicenseMissing_shouldNotCacheFailure() throws Exception {
        when(validator.getConfiguredLicense()).thenReturn(null);

        MockHttpServletResponse first = dispatch();
        MockHttpServletResponse second = dispatch();

        assertEquals(403, first.getStatus());
        assertEquals(403, second.getStatus());
        assertFalse(interceptor.signatureCached(), () -> "失败结果不应写入缓存，实际: " + interceptor.signatureCached());
    }

    @Test
    @DisplayName("验签失败：两次请求均 403 且缓存保持为空")
    void preHandle_whenSignatureInvalid_shouldNotCacheFailure() throws Exception {
        when(validator.getConfiguredLicense()).thenReturn("dummy-license");
        when(validator.verify(anyString(), anyString()))
            .thenReturn(LicenseValidator.LicenseVerifyResult.error("bad signature",
                LicenseValidator.VerifyStatus.INVALID_SIGNATURE));

        MockHttpServletResponse first = dispatch();
        MockHttpServletResponse second = dispatch();

        assertEquals(403, first.getStatus());
        assertEquals(403, second.getStatus());
        assertFalse(interceptor.signatureCached(), () -> "失败结果不应写入缓存，实际: " + interceptor.signatureCached());
    }
}
