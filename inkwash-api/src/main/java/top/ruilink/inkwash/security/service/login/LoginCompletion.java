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

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

import lombok.extern.slf4j.Slf4j;
import top.ruilink.inkwash.base.domain.AccountView;
import top.ruilink.inkwash.base.event.LoginContext;
import top.ruilink.inkwash.base.event.LoginEvent;
import top.ruilink.inkwash.base.exception.BusinessException;
import top.ruilink.inkwash.security.service.LoginAttemptService;
import top.ruilink.inkwash.security.service.TokenService;
import top.ruilink.inkwash.system.domain.SysUser;
import top.ruilink.inkwash.system.enums.UserStatus;
import top.ruilink.inkwash.system.service.UserService;

/**
 * Login completion seam: owns the post-authentication success flow once the
 * strategy resolved the login channel and authenticated.
 *
 * @author Dyllon
 * @since 0.5.1
 */
@Slf4j
@Component
public class LoginCompletion {

    private final LoginAttemptService loginAttemptService;
    private final UserService userService;
    private final TokenService tokenService;
    private final ApplicationEventPublisher eventPublisher;

    public LoginCompletion(LoginAttemptService loginAttemptService, UserService userService, TokenService tokenService,
        ApplicationEventPublisher eventPublisher) {
        this.loginAttemptService = loginAttemptService;
        this.userService = userService;
        this.tokenService = tokenService;
        this.eventPublisher = eventPublisher;
    }

    /**
     * Completes a successful login: records it, loads and validates the user,
     * issues tokens and publishes the success login event.
     *
     * @param result   the authenticated login result
     * @param principal the authenticated principal, may be null
     * @param ip       the client IP, may be null
     * @param userAgent the User-Agent, may be null
     * @return the account view carrying the issued tokens
     */
    public AccountView complete(LoginResult result, Object principal, String ip, String userAgent) {
        loginAttemptService.recordLoginSuccess(result.subject());

        SysUser user = userService.getById(result.userId());
        if (user == null || !UserStatus.ENABLE.equals(user.getStatus())) {
            throw new BusinessException("error.user.not_found");
        }

        AccountView accountView = tokenService.generateTokens(user.getId(), result.subject(), result.authType().getCode());

        log.info("用户登录成功, userId={}, username={}, authType={}", user.getId(), result.subject(), result.authType());

        try {
            eventPublisher.publishEvent(
                new LoginEvent(principal, new LoginContext(user.getId(), result.subject(), result.authType(), ip, userAgent),
                    true, null));
        } catch (Exception e) {
            log.warn("记录登录日志失败: {}", e.getMessage());
        }

        return accountView;
    }
}
