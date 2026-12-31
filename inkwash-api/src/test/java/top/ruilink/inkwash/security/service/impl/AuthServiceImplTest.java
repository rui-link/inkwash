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
package top.ruilink.inkwash.security.service.impl;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import jakarta.servlet.http.Cookie;
import top.ruilink.inkwash.base.domain.AccountView;
import top.ruilink.inkwash.base.enums.AuthType;
import top.ruilink.inkwash.base.exception.BusinessException;
import top.ruilink.inkwash.base.support.crypto.CryptoUtil;
import top.ruilink.inkwash.base.support.sms.SmsSenderProvider;
import top.ruilink.inkwash.security.api.param.SmsCodeParam;
import top.ruilink.inkwash.security.guard.AuthCookieProperties;
import top.ruilink.inkwash.security.guard.RateLimitProperties;
import top.ruilink.inkwash.security.guard.RateLimiterService;
import top.ruilink.inkwash.security.jwt.AuthCookieService;
import top.ruilink.inkwash.security.jwt.JwtProperties;
import top.ruilink.inkwash.security.jwt.JwtTokenProvider;
import top.ruilink.inkwash.security.service.LoginAttemptService;
import top.ruilink.inkwash.security.service.QrEventSink;
import top.ruilink.inkwash.security.service.TokenService;
import top.ruilink.inkwash.security.service.login.LoginCompletion;
import top.ruilink.inkwash.security.service.login.LoginStrategyFactory;
import top.ruilink.inkwash.security.service.PasswordPolicyService;
import top.ruilink.inkwash.system.config.RegisterProperties;
import top.ruilink.inkwash.system.domain.SysAccount;
import top.ruilink.inkwash.system.domain.SysUser;
import top.ruilink.inkwash.system.service.AccountService;
import top.ruilink.inkwash.system.service.IdentityService;
import top.ruilink.inkwash.system.service.UserService;
import top.ruilink.inkwash.security.service.CaptchaService;

/**
 * Logout unit tests: cookie-mode logouts must revoke both the access token and
 * the whole refresh token family.
 *
 * @author Dyllon
 * @since 0.5.1
 */
@ExtendWith(MockitoExtension.class)
class AuthServiceImplTest {

    @Mock
    private CaptchaService captchaService;
    @Mock
    private LoginAttemptService loginAttemptService;
    @Mock
    private TokenService tokenService;
    @Mock
    private AccountService accountService;
    @Mock
    private ApplicationEventPublisher eventPublisher;
    @Mock
    private UserService userService;
    @Mock
    private IdentityService identityService;
    @Mock
    private PasswordPolicyService passwordPolicyService;
    @Mock
    private LoginStrategyFactory loginStrategyFactory;
    @Mock
    private LoginCompletion loginCompletion;
    @Mock
    private QrEventSink qrEventSinkAdapter;
    @Mock
    private ObjectProvider<SmsSenderProvider> smsSenderProvider;

    private AuthServiceImpl service() {
        JwtProperties jwtProperties = new JwtProperties();
        jwtProperties.setHeader("Authorization");
        jwtProperties.setTokenPrefix("Bearer");
        return service(jwtProperties);
    }

    private AuthServiceImpl service(JwtProperties jwtProperties) {
        AuthCookieService cookieService = new AuthCookieService(new AuthCookieProperties(), jwtProperties);
        return new AuthServiceImpl(captchaService, tokenService, accountService, eventPublisher,
            userService, identityService, passwordPolicyService, loginStrategyFactory, loginCompletion, cookieService,
            new JwtTokenProvider(jwtProperties), new RegisterProperties(), new RateLimiterService(),
            new RateLimitProperties(), qrEventSinkAdapter,
            new CryptoUtil(
                new BCryptPasswordEncoder()), smsSenderProvider);
    }

    @Nested
    @DisplayName("logout tests")
    class LogoutTests {

        @Test
        @DisplayName("logout in cookie mode simultaneously revokes the access cookie and the refresh token family")
        void logout_CookieMode_RevokesAccessTokenAndRefreshFamily() {
            MockHttpServletRequest request = new MockHttpServletRequest();
            request.setCookies(new Cookie("secure_access", "access-cookie-val"),
                new Cookie("secure_refresh", "refresh-cookie-val"));

            assertDoesNotThrow(() -> service().logout(request));

            verify(tokenService).revokeToken("access-cookie-val");
            verify(tokenService).revokeFamily("refresh-cookie-val");
        }

        @Test
        @DisplayName("login out in Bearer header mode still revokes the access token and does not revoke a family")
        void logout_BearerMode_RevokesAccessToken_NoFamilyCall() {
            MockHttpServletRequest request = new MockHttpServletRequest();
            request.addHeader("Authorization", "Bearer header-access-val");

            assertDoesNotThrow(() -> service().logout(request));

            verify(tokenService).revokeToken("header-access-val");
            verify(tokenService, never()).revokeFamily(anyString());
        }

        @Test
        @DisplayName("logout honors the configured JWT header and token prefix")
        void logout_CustomHeaderAndPrefix_RevokesParsedToken() {
            JwtProperties jwtProperties = new JwtProperties();
            jwtProperties.setHeader("X-Token");
            jwtProperties.setTokenPrefix("Token");
            MockHttpServletRequest request = new MockHttpServletRequest();
            request.addHeader("X-Token", "Token configured-access-val");

            assertDoesNotThrow(() -> service(jwtProperties).logout(request));

            verify(tokenService).revokeToken("configured-access-val");
            verify(tokenService, never()).revokeFamily(anyString());
        }

        @Test
        @DisplayName("logging out without any credential does not throw")
        void logout_NoCredentials_DoesNotThrow() {
            MockHttpServletRequest request = new MockHttpServletRequest();

            assertDoesNotThrow(() -> service().logout(request));

            verify(tokenService, never()).revokeToken(anyString());
            verify(tokenService, never()).revokeFamily(anyString());
        }
    }

    @Nested
    @DisplayName("QR confirm account reuse tests")
    class ConfirmQrCodeTests {

        @AfterEach
        void tearDown() {
            SecurityContextHolder.clearContext();
        }

        private void givenAuthenticatedUser(long userId) {
            SecurityContextHolder.getContext()
                .setAuthentication(new UsernamePasswordAuthenticationToken(String.valueOf(userId), "n/a"));
        }

        private SysUser user(long id) {
            SysUser user = new SysUser();
            user.setId(id);
            return user;
        }

        private AccountView accountView() {
            AccountView view = new AccountView();
            view.setCredential("access-token:refresh-token");
            return view;
        }

        @Test
        @DisplayName("首次扫码确认只为该用户建一行 QR 通道账号")
        void confirmQrCode_FirstConfirm_CreatesSingleQrAccount() {
            givenAuthenticatedUser(42L);
            when(captchaService.getScannedUser("qr-abc")).thenReturn(null);
            doNothing().when(captchaService).scanQrCode("qr-abc", 42L);
            doNothing().when(captchaService).confirmQrCode("qr-abc", 42L);
            lenient().doNothing().when(captchaService).setQrToken(anyString(), anyString());
            when(userService.getById(42L)).thenReturn(user(42L));
            when(accountService.listByUserId(42L)).thenReturn(List.of());
            when(tokenService.generateTokens(42L, "qr-abc", AuthType.QR_CODE.getCode())).thenReturn(accountView());

            service().confirmQrCode("qr-abc");

            ArgumentCaptor<SysAccount> captor = ArgumentCaptor.forClass(SysAccount.class);
            verify(accountService).create(captor.capture());
            SysAccount created = captor.getValue();
            assertEquals("qr-abc", created.getIdentity());
            assertEquals(AuthType.QR_CODE, created.getAuthType());
            assertEquals(42L, created.getUserId());
            verify(captchaService).setQrToken("qr-abc", "access-token:refresh-token");
        }

        @Test
        @DisplayName("同一用户再次扫码（新 qrCodeId）复用既有 identity，不再膨胀新行")
        void confirmQrCode_ExistingQrAccount_ReusesIdentity_NoNewRow() {
            givenAuthenticatedUser(42L);
            SysAccount existing = new SysAccount();
            existing.setUserId(42L);
            existing.setIdentity("qr-legacy-1");
            existing.setAuthType(AuthType.QR_CODE);
            when(captchaService.getScannedUser("qr-xyz")).thenReturn(42L);
            doNothing().when(captchaService).scanQrCode("qr-xyz", 42L);
            doNothing().when(captchaService).confirmQrCode("qr-xyz", 42L);
            lenient().doNothing().when(captchaService).setQrToken(anyString(), anyString());
            when(userService.getById(42L)).thenReturn(user(42L));
            when(accountService.listByUserId(42L)).thenReturn(List.of(existing));
            when(tokenService.generateTokens(42L, "qr-legacy-1", AuthType.QR_CODE.getCode())).thenReturn(accountView());

            service().confirmQrCode("qr-xyz");

            verify(accountService, never()).create(any(SysAccount.class));
            verify(tokenService).generateTokens(42L, "qr-legacy-1", AuthType.QR_CODE.getCode());
            verify(captchaService).setQrToken("qr-xyz", "access-token:refresh-token");
        }
    }

    @Test
    @DisplayName("扫码状态接口对短手机号也必须完整脱敏")
    void getScannedInfo_ShortPhone_FullyMasked() {
        SysUser shortPhoneUser = new SysUser();
        shortPhoneUser.setId(9L);
        shortPhoneUser.setNickname("tester");
        shortPhoneUser.setPhone("12345");
        when(captchaService.getScannedUser("qr-short")).thenReturn(9L);
        when(userService.getById(9L)).thenReturn(shortPhoneUser);

        var view = service().getScannedInfo("qr-short");

        assertEquals("*****", view.phone());
    }

    @Test
    @DisplayName("未配置短信通道时发送验证码返回 503，而非静默成功")
    void sendSmsCode_NoConfiguredChannel_Returns503() {
        when(captchaService.verifyCaptcha("c1", "1234")).thenReturn(true);

        var ex = assertThrows(BusinessException.class,
            () -> service().sendSmsCode(
                new SmsCodeParam("13800138000", "c1", "1234")));

        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, ex.getHttpStatus());
        assertEquals("error.sms.channel_unavailable", ex.getMessageKey());
        verify(captchaService, never()).generateSmsCode(anyString());
    }
}
