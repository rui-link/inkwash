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
package top.ruilink.inkwash.security.service.login;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import top.ruilink.inkwash.base.enums.AuthType;
import top.ruilink.inkwash.base.support.crypto.CryptoUtil;
import top.ruilink.inkwash.security.api.param.LoginParam;
import top.ruilink.inkwash.security.api.param.OAuth2LoginParam;
import top.ruilink.inkwash.security.api.param.PasswordLoginParam;
import top.ruilink.inkwash.security.api.param.QrLoginParam;
import top.ruilink.inkwash.security.api.param.SmsLoginParam;
import top.ruilink.inkwash.security.jwt.CredentialProperties;
import top.ruilink.inkwash.security.service.CaptchaService;
import top.ruilink.inkwash.security.service.LoginAttemptService;
import top.ruilink.inkwash.security.service.OAuth2LoginService;
import top.ruilink.inkwash.system.config.RegisterProperties;
import top.ruilink.inkwash.system.service.AccountService;
import top.ruilink.inkwash.system.service.IdentityService;
import top.ruilink.inkwash.system.service.UserService;

/**
 * Auth channel resolution must have a single source of truth: the strategy
 * factory resolves the login channel, the caller must not keep a private copy.
 *
 * @author Dyllon
 * @since 0.5.1
 */
class AuthTypeResolverTest {

    private LoginStrategyFactory factoryWith(LoginStrategy... strategies) {
        return new LoginStrategyFactory(List.of(strategies));
    }

    private static final class StubLoginStrategy implements LoginStrategy {

        private final AuthType authType;
        private final Class<? extends LoginParam> supportedParamType;

        StubLoginStrategy(AuthType authType, Class<? extends LoginParam> supportedParamType) {
            this.authType = authType;
            this.supportedParamType = supportedParamType;
        }

        @Override
        public boolean supports(LoginParam loginParam) {
            return supportedParamType.isInstance(loginParam);
        }

        @Override
        public AuthType authType() {
            return authType;
        }

        @Override
        public LoginResult authenticate(LoginParam loginParam) {
            throw new UnsupportedOperationException();
        }
    }

    private static PasswordLoginParam passwordParam(AuthType explicitAuthType) {
        return new PasswordLoginParam("alice", "pw", null, null, explicitAuthType);
    }

    @Test
    @DisplayName("显式 authType 优先于策略")
    void resolveAuthType_ExplicitAuthTypeWins() {
        LoginStrategyFactory factory = factoryWith(new StubLoginStrategy(AuthType.PASSWORD, PasswordLoginParam.class));

        assertEquals(AuthType.SMS_CODE, factory.resolveAuthType(passwordParam(AuthType.SMS_CODE)));
    }

    @Test
    @DisplayName("显式 authType 与参数子类型冲突时，策略仍按 supports 选择")
    void getStrategy_SelectsBySupportsEvenWhenExplicitAuthTypeDisagrees() {
        LoginStrategyFactory factory = factoryWith(
            new StubLoginStrategy(AuthType.SMS_CODE, SmsLoginParam.class),
            new StubLoginStrategy(AuthType.PASSWORD, PasswordLoginParam.class));

        assertEquals(AuthType.PASSWORD, factory.getStrategy(passwordParam(AuthType.SMS_CODE)).authType());
    }

    @Test
    @DisplayName("PasswordLoginParam 默认映射为 PASSWORD")
    void resolveAuthType_PasswordParamDefaultsToPassword() {
        LoginStrategyFactory factory = factoryWith(new StubLoginStrategy(AuthType.OAUTH2, SmsLoginParam.class),
            new StubLoginStrategy(AuthType.PASSWORD, PasswordLoginParam.class));

        assertEquals(AuthType.PASSWORD, factory.resolveAuthType(passwordParam(null)));
    }

    @Test
    @DisplayName("SmsLoginParam 默认映射为 SMS_CODE")
    void resolveAuthType_SmsParamDefaultsToSmsCode() {
        LoginStrategyFactory factory = factoryWith(new StubLoginStrategy(AuthType.OAUTH2, PasswordLoginParam.class),
            new StubLoginStrategy(AuthType.SMS_CODE, SmsLoginParam.class));

        assertEquals(AuthType.SMS_CODE, factory.resolveAuthType(new SmsLoginParam("13800138000", "123456", null)));
    }

    @Test
    @DisplayName("QrLoginParam 默认映射为 QR_CODE")
    void resolveAuthType_QrParamDefaultsToQrCode() {
        LoginStrategyFactory factory = factoryWith(new StubLoginStrategy(AuthType.OAUTH2, PasswordLoginParam.class),
            new StubLoginStrategy(AuthType.QR_CODE, QrLoginParam.class));

        assertEquals(AuthType.QR_CODE, factory.resolveAuthType(new QrLoginParam("qr-abc", null)));
    }

    @Test
    @DisplayName("OAuth2LoginParam 默认映射为 OAUTH2")
    void resolveAuthType_OAuth2ParamDefaultsToOauth2() {
        LoginStrategyFactory factory = factoryWith(new StubLoginStrategy(AuthType.PASSWORD, PasswordLoginParam.class),
            new StubLoginStrategy(AuthType.OAUTH2, OAuth2LoginParam.class));

        assertEquals(AuthType.OAUTH2,
            factory.resolveAuthType(new OAuth2LoginParam("openid-1", "google", "open-id", null)));
    }

    @Test
    @DisplayName("未注册策略的参数回退为 PASSWORD")
    void resolveAuthType_UnknownParamDefaultsToPassword() {
        LoginStrategyFactory factory = factoryWith(new StubLoginStrategy(AuthType.OAUTH2, SmsLoginParam.class));

        assertEquals(AuthType.PASSWORD, factory.resolveAuthType(passwordParam(null)));
    }

    @Test
    @DisplayName("四个真实策略各自声明正确的渠道")
    void resolveAuthType_RealStrategies_MapEveryChannel() {
        LoginStrategyFactory factory = factoryWith(
            new PasswordLoginStrategy(mock(CaptchaService.class), mock(LoginAttemptService.class),
                mock(AccountService.class), mock(UserService.class), mock(IdentityService.class),
                new CredentialProperties(), mock(CryptoUtil.class)),
            new SmsLoginStrategy(mock(CaptchaService.class), mock(LoginAttemptService.class),
                mock(UserService.class), mock(IdentityService.class), new RegisterProperties()),
            new QrCodeLoginStrategy(mock(CaptchaService.class), mock(AccountService.class), mock(UserService.class),
                mock(IdentityService.class)),
            new OAuth2LoginStrategy(mock(OAuth2LoginService.class)));

        assertEquals(AuthType.PASSWORD, factory.resolveAuthType(passwordParam(null)));
        assertEquals(AuthType.SMS_CODE, factory.resolveAuthType(new SmsLoginParam("13800138000", "123456", null)));
        assertEquals(AuthType.QR_CODE, factory.resolveAuthType(new QrLoginParam("qr-abc", null)));
        assertEquals(AuthType.OAUTH2,
            factory.resolveAuthType(new OAuth2LoginParam("openid-1", "google", "open-id", null)));
    }
}
