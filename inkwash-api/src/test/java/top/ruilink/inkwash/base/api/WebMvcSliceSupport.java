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
package top.ruilink.inkwash.base.api;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.cors.CorsConfigurationSource;

import top.ruilink.inkwash.base.support.file.config.FileStorageProperties;
import top.ruilink.inkwash.security.adapter.SysUserDetailsService;
import top.ruilink.inkwash.security.config.CorsConfig;
import top.ruilink.inkwash.security.config.SecurityConfig;
import top.ruilink.inkwash.security.guard.AuthCookieProperties;
import top.ruilink.inkwash.security.guard.OriginCheckCsrfFilter;
import top.ruilink.inkwash.security.guard.RateLimitProperties;
import top.ruilink.inkwash.security.guard.RateLimiterService;
import top.ruilink.inkwash.security.jwt.AuthCookieService;
import top.ruilink.inkwash.security.jwt.JwtTokenProvider;
import top.ruilink.inkwash.security.license.LicenseInterceptor;
import top.ruilink.inkwash.security.oauth2.OAuth2LoginSuccessHandler;
import top.ruilink.inkwash.security.oauth2.OAuth2UserAdapter;
import top.ruilink.inkwash.security.service.TokenService;

import tools.jackson.databind.json.JsonMapper;

/**
 * Shared slice-test wiring: the real security chain, the servlet-layer filters
 * it registers, and mocks for everything those filters and {@link SecurityConfig}
 * need from the service layer.
 *
 * <p>
 * Filters are deliberately kept real (only their collaborators are mocked) so
 * each test exercises the production filter order. The auth rate limiter and the
 * Origin CSRF check are switched off through their properties so requests are
 * not rejected before reaching the controller; the license interceptor is
 * mocked because licensing is orthogonal to controller authorization.
 * </p>
 *
 * @author Dyllon
 * @since 0.5.1
 */
@Import({ SecurityConfig.class, WebMvcSliceSupport.StorageConfig.class })
public abstract class WebMvcSliceSupport {

    @MockitoBean
    protected JwtTokenProvider jwtTokenProvider;

    @MockitoBean
    protected SysUserDetailsService sysUserDetailsService;

    @MockitoBean
    protected TokenService tokenService;

    @MockitoBean
    protected AuthCookieService authCookieService;

    @MockitoBean
    protected CorsConfig corsConfig;

    @MockitoBean
    protected AuthCookieProperties authCookieConfig;

    @MockitoBean
    protected RateLimiterService rateLimiterService;

    @MockitoBean
    protected RateLimitProperties rateLimitProperties;

    @MockitoBean
    protected LicenseInterceptor licenseInterceptor;

    @MockitoBean
    protected CorsConfigurationSource corsConfigurationSource;

    @MockitoBean
    protected OAuth2UserAdapter oauth2UserService;

    @MockitoBean
    protected OAuth2LoginSuccessHandler oauth2LoginSuccessHandler;

    @BeforeEach
    void letRequestsThroughLicenseInterceptor() throws Exception {
        when(licenseInterceptor.preHandle(any(), any(), any())).thenReturn(true);
    }

    /**
     * Uploads are served from a real {@link FileStorageProperties} bean so
     * {@code FileWebMvcConfig} can register its resource handler with the
     * production defaults.
     */
    @TestConfiguration
    static class StorageConfig {

        @Bean
        FileStorageProperties fileStorageProperties() {
            return new FileStorageProperties();
        }

        /**
         * Mirrors {@code OriginCheckCsrfConfig}, which is a plain
         * {@code @Configuration} and therefore outside the MVC slice.
         */
        @Bean
        OriginCheckCsrfFilter originCheckCsrfFilter(CorsConfig corsConfig, AuthCookieProperties authCookieConfig,
            JsonMapper jsonMapper) {
            return new OriginCheckCsrfFilter(corsConfig, authCookieConfig, jsonMapper);
        }
    }
}
