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
package top.ruilink.inkwash.security.service.login;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import top.ruilink.inkwash.base.enums.AuthType;
import top.ruilink.inkwash.base.exception.BusinessException;
import top.ruilink.inkwash.base.support.crypto.CryptoUtil;
import top.ruilink.inkwash.security.api.param.PasswordLoginParam;
import top.ruilink.inkwash.security.jwt.CredentialProperties;
import top.ruilink.inkwash.security.service.CaptchaService;
import top.ruilink.inkwash.security.service.LoginAttemptService;
import top.ruilink.inkwash.system.domain.SysAccount;
import top.ruilink.inkwash.system.domain.credential.PasswordCredential;
import top.ruilink.inkwash.system.service.AccountService;
import top.ruilink.inkwash.system.service.IdentityService;
import top.ruilink.inkwash.system.service.UserService;

/**
 * Password login failure paths must be indistinguishable between "no such
 * account" and "wrong password".
 *
 * @author Dyllon
 * @since 0.5.1
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("密码登录失败路径不枚举账号")
class PasswordLoginStrategyTest {

    @Mock
    private CaptchaService captchaService;
    @Mock
    private LoginAttemptService loginAttemptService;
    @Mock
    private AccountService accountService;
    @Mock
    private UserService userService;
    @Mock
    private IdentityService identityService;

    private PasswordLoginStrategy strategy;

    private final CredentialProperties credentialConfig = new CredentialProperties();

    @BeforeEach
    void setUp() throws Exception {
        var field = CryptoUtil.class.getDeclaredField("passwordEncoder");
        field.setAccessible(true);
        field.set(null, new BCryptPasswordEncoder(10));
        strategy = new PasswordLoginStrategy(captchaService, loginAttemptService, accountService, userService,
            identityService, credentialConfig);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private static PasswordLoginParam login(String identity, String password) {
        return new PasswordLoginParam(identity, password, null, null, AuthType.PASSWORD);
    }

    @Test
    @DisplayName("账号不存在与密码错误对外同一文案，且不记录失败计数")
    void authenticate_UnknownAccount_SameMessageAsWrongPassword() {
        when(loginAttemptService.isLocked("ghost")).thenReturn(false);
        when(loginAttemptService.getRemainingAttempts("ghost")).thenReturn(5);
        when(accountService.findByIdentityAndType("ghost", AuthType.PASSWORD)).thenReturn(null);

        BusinessException ex = assertThrows(BusinessException.class,
            () -> strategy.authenticate(login("ghost", "whatever")));

        assertEquals("error.auth.password_error", ex.getMessageKey());
        verify(loginAttemptService, never()).recordLoginFailure(anyString());
    }

    @Test
    @DisplayName("存在账号但密码错误也是同一文案")
    void authenticate_WrongPassword_SameMessageKey() {
        when(loginAttemptService.isLocked("alice")).thenReturn(false);
        when(loginAttemptService.getRemainingAttempts("alice")).thenReturn(6, 5);
        SysAccount account = new SysAccount();
        account.setUserId(7L);
        account.setIdentity("alice");
        account.setAuthType(AuthType.PASSWORD);
        account.setCredential(new PasswordCredential(new BCryptPasswordEncoder(10).encode("real-pass")));
        when(accountService.findByIdentityAndType("alice", AuthType.PASSWORD)).thenReturn(account);
        doNothing().when(loginAttemptService).recordLoginFailure("alice");

        BusinessException wrongPassword = assertThrows(BusinessException.class,
            () -> strategy.authenticate(login("alice", "bad-guess")));

        assertEquals("error.auth.password_error", wrongPassword.getMessageKey());
    }
}
