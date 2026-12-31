package top.ruilink.inkwash.security.license;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.http.ProblemDetail;

import tools.jackson.databind.json.JsonMapper;

import top.ruilink.inkwash.base.service.InMemoryCacheService;
import top.ruilink.inkwash.base.support.i18n.LocaleUtil;

/**
 * License 错误响应统一为 RFC 9457 ProblemDetail。
 *
 * <p>此前 LicenseInterceptor 手写 {@code {"code":40003,...}} JSON，与全局
 * ProblemDetail 契约不一致；前端需两套解析。修复后 license/tier 错误同为
 * application/problem+json，扩展字段（code/requireLicense/tierExceeded 等）
 * 作为 ProblemDetail properties 保留，前端 isLicenseError 契约不变。</p>
 */
@DisplayName("License 错误响应 ProblemDetail 契约")
class LicenseInterceptorErrorContractTest {

    static {
        var source = new ResourceBundleMessageSource();
        source.setBasename("i18n/messages");
        source.setDefaultEncoding("UTF-8");
        new LocaleUtil(source);
    }

    private final LicenseValidator validator = mock(LicenseValidator.class);
    private final TierService tierService = mock(TierService.class);
    private final LicenseProperties config = new LicenseProperties();

    private LicenseInterceptor interceptor() {
        LicenseInterceptor interceptor = new LicenseInterceptor(validator, tierService, config,
            JsonMapper.builder().build(), new InMemoryCacheService());
        interceptor.init();
        return interceptor;
    }

    private MockHttpServletResponse dispatch(LicenseInterceptor interceptor) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/system/users");
        MockHttpServletResponse response = new MockHttpServletResponse();
        interceptor.preHandle(request, response, new Object());
        return response;
    }

    @Test
    @DisplayName("license 缺失：403 + application/problem+json + requireLicense 扩展属性")
    void sendLicenseError_shouldReturnProblemDetail() throws Exception {
        when(validator.getConfiguredLicense()).thenReturn(null);

        MockHttpServletResponse response = dispatch(interceptor());

        assertEquals(403, response.getStatus());
        assertTrue(response.getContentType().contains(MediaType.APPLICATION_PROBLEM_JSON_VALUE),
            () -> "应为 problem+json，实际: " + response.getContentType());

        ProblemDetail pd = JsonMapper.builder().build().readValue(response.getContentAsString(), ProblemDetail.class);
        assertNotNull(pd.getDetail());
        assertEquals(LocaleUtil.getValue("error.license.no_license"), pd.getDetail(),
            "detail 必须通过 error.license.no_license 从语言包解析");
        assertEquals(403, pd.getStatus());
        assertNotNull(pd.getTitle());
        assertEquals(40003, pd.getProperties().get("code"));
        assertEquals(Boolean.TRUE, pd.getProperties().get("requireLicense"));
        assertEquals("NO_LICENSE", pd.getProperties().get("status"));
        assertNotNull(pd.getProperties().get("warning"));
    }

    @Test
    @DisplayName("tier 超限：403 + ProblemDetail + tier 扩展属性，无手写 JSON")
    void sendTierExceededError_shouldReturnProblemDetail() throws Exception {
        when(validator.getConfiguredLicense()).thenReturn("dummy-license");
        when(validator.verify(anyString(), anyString())).thenReturn(validTrialResult());
        when(tierService.checkAccess(any(), anyString())).thenReturn(new TierService.TierCheckResult(
            false, true, 11, 10, "trial", List.of("system")));

        MockHttpServletResponse response = dispatch(interceptor());

        assertEquals(403, response.getStatus());
        assertTrue(response.getContentType().contains(MediaType.APPLICATION_PROBLEM_JSON_VALUE),
            () -> "应为 problem+json，实际: " + response.getContentType());

        ProblemDetail pd = JsonMapper.builder().build().readValue(response.getContentAsString(), ProblemDetail.class);
        assertEquals(40003, pd.getProperties().get("code"));
        assertEquals(Boolean.TRUE, pd.getProperties().get("tierExceeded"));
        assertEquals("trial", pd.getProperties().get("edition"));
        assertEquals(11, ((Number) pd.getProperties().get("currentUserCount")).intValue());
        assertEquals(10, ((Number) pd.getProperties().get("maxUsers")).intValue());
        assertNotNull(pd.getProperties().get("allowedModules"));
        assertNotNull(pd.getDetail());
    }

    private LicenseValidator.LicenseVerifyResult validTrialResult() {
        return LicenseValidator.LicenseVerifyResult.builder()
            .success(true)
            .message("OK")
            .status(LicenseValidator.VerifyStatus.VALID)
            .build();
    }
}
