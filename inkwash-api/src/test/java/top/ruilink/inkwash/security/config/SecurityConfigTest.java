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
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */
package top.ruilink.inkwash.security.config;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Profile;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;

import top.ruilink.inkwash.base.consts.AuthConsts;

/** Guards the OAuth callback contract and its fail-fast startup validation. */
class SecurityConfigTest {

    @Test
    @DisplayName("OAuth 安全链按共享 profile 激活")
    void oauthFilterChainUsesSharedProfile() throws Exception {
        Profile profile = SecurityConfig.class
            .getDeclaredMethod("oauth2ClientRedirectFilterChain", HttpSecurity.class).getAnnotation(Profile.class);
        assertEquals(1, profile.value().length);
        assertEquals(AuthConsts.OAUTH_PROFILE, profile.value()[0]);
    }

    @Test
    @DisplayName("redirect-uri 与共享模板不一致时启动失败")
    void mismatchedRedirectUriFailsFast() {
        MockEnvironment environment = oauthEnvironment();
        environment.setProperty(OAuthContractValidator.REDIRECT_URI_PROPERTY,
            "{baseUrl}/login/oauth2/code/github");

        IllegalStateException error = assertThrows(IllegalStateException.class,
            () -> OAuthContractValidator.validate(environment, new ClassPathResource("application-oauth.yaml")));

        assertTrue(error.getMessage().contains(OAuthContractValidator.REDIRECT_URI_PROPERTY));
        assertTrue(error.getMessage().contains(AuthConsts.OAUTH_REDIRECT_URI_TEMPLATE));
        assertTrue(error.getMessage().contains("{baseUrl}/login/oauth2/code/github"));
    }

    @Test
    @DisplayName("application-oauth.yaml 的 on-profile 与共享 profile 不一致时启动失败")
    void mismatchedOnProfileFailsFast() {
        MockEnvironment environment = oauthEnvironment();
        environment.setProperty(OAuthContractValidator.REDIRECT_URI_PROPERTY, AuthConsts.OAUTH_REDIRECT_URI_TEMPLATE);
        String brokenYaml = """
            spring:
              config:
                activate:
                  on-profile: not-oauth
            """;

        IllegalStateException error = assertThrows(IllegalStateException.class,
            () -> OAuthContractValidator.validate(environment,
                new ByteArrayResource(brokenYaml.getBytes(StandardCharsets.UTF_8))));

        assertTrue(error.getMessage().contains("on-profile"));
        assertTrue(error.getMessage().contains(AuthConsts.OAUTH_PROFILE));
        assertTrue(error.getMessage().contains("not-oauth"));
    }

    @Test
    @DisplayName("配置一致时 OAuth 校验通过，HTTP 契约不变")
    void validOAuthContractPasses() {
        MockEnvironment environment = oauthEnvironment();
        environment.setProperty(OAuthContractValidator.REDIRECT_URI_PROPERTY, AuthConsts.OAUTH_REDIRECT_URI_TEMPLATE);

        assertDoesNotThrow(
            () -> OAuthContractValidator.validate(environment, new ClassPathResource("application-oauth.yaml")));
    }

    @Test
    @DisplayName("未启用 OAuth 且没有注册配置时不执行校验")
    void inactiveOAuthSkipsValidation() {
        assertDoesNotThrow(() -> OAuthContractValidator.validate(new MockEnvironment(),
            new ClassPathResource("application-oauth.yaml")));
    }

    private static MockEnvironment oauthEnvironment() {
        MockEnvironment environment = new MockEnvironment();
        environment.setActiveProfiles(AuthConsts.OAUTH_PROFILE);
        return environment;
    }

}
