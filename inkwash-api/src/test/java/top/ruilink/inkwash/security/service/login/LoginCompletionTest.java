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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import top.ruilink.inkwash.base.domain.AccountView;
import top.ruilink.inkwash.base.enums.AuthType;
import top.ruilink.inkwash.base.event.LoginEvent;
import top.ruilink.inkwash.base.exception.BusinessException;
import top.ruilink.inkwash.security.service.LoginAttemptService;
import top.ruilink.inkwash.security.service.TokenService;
import top.ruilink.inkwash.system.domain.SysUser;
import top.ruilink.inkwash.system.enums.UserStatus;
import top.ruilink.inkwash.system.service.UserService;

/**
 * Login completion seam: the post-authentication success flow must live here
 * once, instead of being copied into the auth service.
 *
 * @author Dyllon
 * @since 0.5.1
 */
@ExtendWith(MockitoExtension.class)
class LoginCompletionTest {

    @Mock
    private LoginAttemptService loginAttemptService;
    @Mock
    private UserService userService;
    @Mock
    private TokenService tokenService;
    @Mock
    private ApplicationEventPublisher eventPublisher;

    private LoginCompletion completion;

    @BeforeEach
    void setUp() {
        completion = new LoginCompletion(loginAttemptService, userService, tokenService, eventPublisher);
    }

    private LoginResult result() {
        return new LoginResult(7L, "alice", AuthType.OAUTH2);
    }

    @Test
    @DisplayName("登录成功：记录登录成功、签发令牌、发布成功登录事件")
    void complete_Success_RecordsAttemptIssuesTokensAndPublishesLoginEvent() {
        SysUser user = new SysUser();
        user.setId(7L);
        user.setStatus(UserStatus.ENABLE);
        when(userService.getById(7L)).thenReturn(user);
        AccountView accountView = new AccountView();
        when(tokenService.generateTokens(7L, "alice", AuthType.OAUTH2.getCode())).thenReturn(accountView);

        AccountView view = completion.complete(result(), "principal-1", "10.0.0.9", "Mozilla/5.0");

        assertEquals(accountView, view);
        verify(loginAttemptService).recordLoginSuccess("alice");
        verify(tokenService).generateTokens(7L, "alice", AuthType.OAUTH2.getCode());
        ArgumentCaptor<LoginEvent> captor = ArgumentCaptor.forClass(LoginEvent.class);
        verify(eventPublisher).publishEvent(captor.capture());
        LoginEvent event = captor.getValue();
        assertTrue(event.success());
        assertNull(event.message());
        assertEquals(7L, event.getContext().userId());
        assertEquals("alice", event.getContext().subject());
        assertEquals(AuthType.OAUTH2, event.getContext().authType());
        assertEquals("10.0.0.9", event.getContext().ip());
        assertEquals("Mozilla/5.0", event.getContext().userAgent());
    }

    @Test
    @DisplayName("登录用户被禁用时抛错用户不存在")
    void complete_DisabledUser_ThrowsUserNotFound() {
        SysUser user = new SysUser();
        user.setId(7L);
        user.setStatus(UserStatus.DISABLE);
        when(userService.getById(7L)).thenReturn(user);

        BusinessException ex = assertThrows(BusinessException.class,
            () -> completion.complete(result(), "principal-1", "10.0.0.9", "Mozilla/5.0"));

        assertEquals("error.user.not_found", ex.getMessageKey());
        verify(loginAttemptService).recordLoginSuccess("alice");
        verify(tokenService, never()).generateTokens(any(), any(), any());
    }

    @Test
    @DisplayName("登录用户缺失时抛错用户不存在")
    void complete_MissingUser_ThrowsUserNotFound() {
        when(userService.getById(7L)).thenReturn(null);

        BusinessException ex = assertThrows(BusinessException.class,
            () -> completion.complete(result(), "principal-1", "10.0.0.9", "Mozilla/5.0"));

        assertEquals("error.user.not_found", ex.getMessageKey());
        verify(tokenService, never()).generateTokens(any(), any(), any());
    }
}
