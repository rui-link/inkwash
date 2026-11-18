/*
 * This file is part of Inkwash.
 * Copyright (C) 2026 ruilink team.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 */
package top.ruilink.inkwash.security.config;

import static org.mockito.Mockito.mock;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.mock.web.MockServletContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;
import org.springframework.web.cors.CorsConfigurationSource;

import top.ruilink.inkwash.security.csrf.OriginCheckCsrfFilter;
import top.ruilink.inkwash.security.handler.OAuth2LoginSuccessHandler;
import top.ruilink.inkwash.security.jwt.JwtAuthenticationFilter;
import top.ruilink.inkwash.security.ratelimit.AuthRateLimitFilter;
import top.ruilink.inkwash.security.service.impl.OAuth2UserServiceImpl;

/**
 * Only {@code /api/**} and {@code /actuator/**} had a filter chain; everything
 * else — any future servlet, any stray controller mapping — passed with no
 * security at all. A catch-all chain must exist and must deny by default.
 *
 * @author Dyllon
 * @since 0.5.1
 */
class SecurityChainDefaultDenyTest {

    private AnnotationConfigWebApplicationContext context;
    private MockMvc mockMvc;

    private void start(String... profiles) {
        context = new AnnotationConfigWebApplicationContext();
        context.setServletContext(new MockServletContext());
        context.getEnvironment().setActiveProfiles(profiles);
        context.register(MockDeps.class, SecurityConfig.class, ProbeController.class);
        context.refresh();
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    /**
     * The collaborators SecurityConfig needs; only their presence matters for chain
     * construction. Declared as beans so they exist before refresh — the web
     * application context has no bean factory to register singletons into until
     * then.
     */
    @Configuration
    static class MockDeps {

        @Bean
        JwtAuthenticationFilter jwtAuthenticationFilter() {
            return mock(JwtAuthenticationFilter.class);
        }

        @Bean
        OriginCheckCsrfFilter originCheckCsrfFilter() {
            return mock(OriginCheckCsrfFilter.class);
        }

        @Bean
        AuthRateLimitFilter authRateLimitFilter() {
            return mock(AuthRateLimitFilter.class);
        }

        @Bean
        CorsConfigurationSource corsConfigurationSource() {
            return mock(CorsConfigurationSource.class);
        }

        @Bean
        OAuth2UserServiceImpl oauth2UserServiceImpl() {
            return mock(OAuth2UserServiceImpl.class);
        }

        @Bean
        OAuth2LoginSuccessHandler oAuth2LoginSuccessHandler() {
            return mock(OAuth2LoginSuccessHandler.class);
        }
    }

    @AfterEach
    void tearDown() {
        if (context != null) {
            context.close();
        }
    }

    @Test
    @DisplayName("没有安全链匹配的路径默认拒绝，而不是放行")
    void unmappedPath_IsDenied() throws Exception {
        start("dev");

        mockMvc.perform(get("/probe/private")).andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("上传目录仍然匿名可读：公开文章图片依赖它")
    void uploadsStayPublic() throws Exception {
        start("dev");

        // 资源处理器返回 404，但绝不能是 401/403
        mockMvc.perform(get("/uploads/2026-11/public/missing.png")).andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("OAuth2 回调静态页仍然匿名可读")
    void oauth2CallbackPageStaysPublic() throws Exception {
        start("dev");

        mockMvc.perform(get("/oauth2-callback.html")).andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("H2 控制台只在 dev 放行；prod 下由兜底链拒绝")
    void h2ConsoleOnlyInDev() throws Exception {
        start("prod");
        mockMvc.perform(get("/h2-console/")).andExpect(status().isForbidden());
        context.close();

        start("dev");
        // 没有 H2 servlet，但放行后是 404 而不是 403
        mockMvc.perform(get("/h2-console/")).andExpect(status().isNotFound());
    }

    @RestController
    static class ProbeController {

        @GetMapping("/probe/private")
        String privateProbe() {
            return "reached";
        }
    }
}
