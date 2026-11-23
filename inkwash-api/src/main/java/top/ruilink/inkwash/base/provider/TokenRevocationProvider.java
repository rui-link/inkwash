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
package top.ruilink.inkwash.base.provider;

/**
 * Token revocation seam declared by {@code base} so upper modules can revoke a
 * user's sessions without importing the {@code security} layer's token service.
 *
 * <p>
 * {@code PasswordResetServiceImpl} must invalidate every token minted for the
 * user after an administrative password reset, but {@code system} is forbidden
 * from depending on {@code security}. The direction is inverted the same way
 * as {@link CurrentUserProvider}: {@code base} declares the abstraction and
 * {@code security.adapter.SecurityTokenRevocationProvider} implements it by
 * delegating to the existing token service.
 *
 * @author Dyllon
 * @since 0.5.1
 */
public interface TokenRevocationProvider {

    /**
     * Revokes every refresh family and active access token minted for the user.
     *
     * @param userId the user ID
     */
    void revokeAllForUser(Long userId);
}