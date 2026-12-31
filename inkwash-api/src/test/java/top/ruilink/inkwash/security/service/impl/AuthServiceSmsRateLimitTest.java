package top.ruilink.inkwash.security.service.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentMatchers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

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
import top.ruilink.inkwash.security.service.CaptchaService;
import top.ruilink.inkwash.security.service.LoginAttemptService;
import top.ruilink.inkwash.security.service.PasswordPolicyService;
import top.ruilink.inkwash.security.service.QrEventSink;
import top.ruilink.inkwash.security.service.TokenService;
import top.ruilink.inkwash.security.service.login.LoginCompletion;
import top.ruilink.inkwash.security.service.login.LoginStrategyFactory;
import top.ruilink.inkwash.system.config.RegisterProperties;
import top.ruilink.inkwash.system.service.AccountService;
import top.ruilink.inkwash.system.service.IdentityService;
import top.ruilink.inkwash.system.service.UserService;

/**
 * 短信验证码手机号维度限流：1 次/60s + 10 次/天，防止短信轰炸。
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("sendSmsCode 手机号维度限流")
class AuthServiceSmsRateLimitTest {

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

    private AuthServiceImpl service;

    @BeforeEach
    void setUp() {
        JwtProperties jwtProperties = new JwtProperties();
        jwtProperties.setHeader("Authorization");
        jwtProperties.setTokenPrefix("Bearer");
        AuthCookieService cookieService = new AuthCookieService(new AuthCookieProperties(), jwtProperties);
        SmsSenderProvider sender = mock(
            SmsSenderProvider.class);
        when(sender.isConfigured()).thenReturn(true);
        @SuppressWarnings("unchecked")
        ObjectProvider<SmsSenderProvider> provider = mock(
            ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(sender);
        service = new AuthServiceImpl(captchaService, tokenService, accountService,
            eventPublisher, userService, identityService, passwordPolicyService, loginStrategyFactory, loginCompletion,
            cookieService,
            new JwtTokenProvider(jwtProperties), new RegisterProperties(), new RateLimiterService(),
            new RateLimitProperties(), qrEventSinkAdapter,
            new CryptoUtil(
                new BCryptPasswordEncoder()), provider);
    }

    private SmsCodeParam param() {
        return new SmsCodeParam("captcha-1", "1234", "13800138000");
    }

    @Test
    @DisplayName("同一手机号 60s 内第二次发码抛 429 限流异常")
    void sendSmsCode_secondWithinWindow_shouldThrow429() {
        when(captchaService.verifyCaptcha(anyCaptchaId(), anyCaptchaCode())).thenReturn(true);

        service.sendSmsCode(param());

        BusinessException ex = assertThrows(BusinessException.class, () -> service.sendSmsCode(param()));
        assertEquals("error.ratelimit.exceeded", ex.getMessageKey());
        assertEquals(429, ex.getHttpStatus().value());
    }

    private static String anyCaptchaId() {
        return ArgumentMatchers.anyString();
    }

    private static String anyCaptchaCode() {
        return ArgumentMatchers.anyString();
    }
}
