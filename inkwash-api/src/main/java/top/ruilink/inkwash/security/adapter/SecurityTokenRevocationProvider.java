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
package top.ruilink.inkwash.security.adapter;

import org.springframework.stereotype.Component;

import top.ruilink.inkwash.base.provider.TokenRevocationProvider;
import top.ruilink.inkwash.security.service.TokenService;

/**
 * Adapts {@link TokenService} to the {@link TokenRevocationProvider} seam so
 * {@code system}'s password reset can revoke tokens without importing any
 * {@code security} type.
 *
 * @author Dyllon
 * @since 0.5.1
 */
@Component
public class SecurityTokenRevocationProvider implements TokenRevocationProvider {

    private final TokenService tokenService;

    public SecurityTokenRevocationProvider(TokenService tokenService) {
        this.tokenService = tokenService;
    }

    @Override
    public void revokeAllForUser(Long userId) {
        tokenService.revokeAllForUser(userId);
    }
}