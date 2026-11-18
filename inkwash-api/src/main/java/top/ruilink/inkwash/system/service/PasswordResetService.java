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
package top.ruilink.inkwash.system.service;

import top.ruilink.inkwash.system.api.view.ResetPasswordView;

/**
 * Administrative password reset, split out of {@code UserService} because its
 * "send first, write second" ordering has a transaction boundary of its own.
 *
 * @author Dyllon
 * @since 0.5.1
 */
public interface PasswordResetService {

    /**
     * Generates a one-time password, mails it, then persists the new credential
     * and revokes the user's existing tokens.
     *
     * @param userId target user
     * @return the reset outcome, never containing the plaintext password
     */
    ResetPasswordView resetPassword(Long userId);
}
