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

import java.util.List;

import org.springframework.stereotype.Component;

import top.ruilink.inkwash.base.enums.AuthType;
import top.ruilink.inkwash.base.exception.BusinessException;
import top.ruilink.inkwash.security.api.param.LoginParam;

/**
 * Login strategy factory.
 *
 * @author Dyllon
 * @since 0.5.1
 */
@Component
public class LoginStrategyFactory {

    private final List<LoginStrategy> strategies;

    public LoginStrategyFactory(List<LoginStrategy> strategies) {
        this.strategies = strategies;
    }

    public LoginStrategy getStrategy(LoginParam loginParam) {
        return strategies.stream().filter(s -> s.supports(loginParam)).findFirst()
            .orElseThrow(() -> new BusinessException("error.auth.unsupported_type"));
    }

    /**
     * Resolves the login channel for the given parameter. An explicit auth type
     * wins; otherwise the registered strategy owning the parameter decides.
     */
    public AuthType resolveAuthType(LoginParam loginParam) {
        AuthType authType = loginParam.authType();
        if (authType != null) {
            return authType;
        }
        return strategies.stream()
            .filter(s -> s.supports(loginParam))
            .findFirst()
            .map(LoginStrategy::authType)
            .orElseGet(() -> AuthType.PASSWORD);
    }
}
