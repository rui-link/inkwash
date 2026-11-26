package top.ruilink.inkwash.security.license;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import tools.jackson.databind.json.JsonMapper;

import top.ruilink.inkwash.base.service.InMemoryCacheService;

/**
 * The sole source of excluded paths is the validated {@link LicenseProperties}
 * bean. Keeping a second hard-coded fallback in the interceptor would make an
 * operator's list only advisory whenever it happened to be empty.
 */
@DisplayName("LicenseInterceptor 只使用 LicenseProperties 的排除路径")
class LicenseInterceptorExcludedPathsTest {

    @Test
    @DisplayName("配置的 excluded-paths 被原样使用")
    void configuredExcludedPathsAreHonored() throws Exception {
        LicenseProperties properties = new LicenseProperties();
        properties.setExcludedPaths(List.of("/custom/public"));
        LicenseInterceptor interceptor = interceptor(properties);

        assertTrue(interceptor.preHandle(request("/custom/public/page"), new MockHttpServletResponse(), new Object()));

        MockHttpServletResponse protectedResponse = new MockHttpServletResponse();
        assertFalse(interceptor.preHandle(request("/api/system/users"), protectedResponse, new Object()),
            "未列入配置的路径不应被放行");
        assertEquals(403, protectedResponse.getStatus());
    }

    @Test
    @DisplayName("空配置不会回退到拦截器内的第二份默认清单")
    void emptyExcludedPathsDoNotFallBackToHardcodedList() throws Exception {
        LicenseProperties properties = new LicenseProperties();
        properties.setExcludedPaths(List.of());
        LicenseInterceptor interceptor = interceptor(properties);

        MockHttpServletResponse response = new MockHttpServletResponse();
        assertFalse(interceptor.preHandle(request("/api/license/info"), response, new Object()),
            "LicenseProperties 是排除路径的唯一来源，空配置不得隐式放行默认路径");
        assertEquals(403, response.getStatus());
    }

    private static LicenseInterceptor interceptor(LicenseProperties properties) {
        LicenseInterceptor interceptor = new LicenseInterceptor(mock(LicenseValidator.class), mock(TierService.class),
            properties, JsonMapper.builder().build(), new InMemoryCacheService());
        interceptor.init();
        return interceptor;
    }

    private static MockHttpServletRequest request(String path) {
        return new MockHttpServletRequest("GET", path);
    }
}
