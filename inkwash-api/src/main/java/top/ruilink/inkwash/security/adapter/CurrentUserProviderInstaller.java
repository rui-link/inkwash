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
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */
package top.ruilink.inkwash.security.adapter;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import top.ruilink.inkwash.base.provider.CurrentUserProvider;
import top.ruilink.inkwash.security.adapter.SecurityUtil;

/**
 * Feeds {@link CurrentUserProvider} from {@link SecurityUtil} at startup.
 *
 * <p>
 * This is the only place where the dependency runs from {@code security} down
 * to {@code base}'s current-user abstraction. Platform code in {@code base}
 * calls {@code CurrentUserProvider} instead of {@code SecurityUtil}, which
 * restores the layering the design document requires (ISS-048).
 *
 * @author Dyllon
 * @since 0.5.1
 */
@Component
public class CurrentUserProviderInstaller {

    public CurrentUserProviderInstaller() {
        CurrentUserProvider.install(SecurityUtil::getCurrentUserIdOrNull);
        CurrentUserProvider.installRequiredUserId(SecurityUtil::getCurrentUserId);
        CurrentUserProvider.installUsername(() -> {
            // Anonymous sessions carry the reserved name "anonymousUser": report
            // null instead so callers treat it as signed-out, not as a username.
            Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
            if (authentication == null || !authentication.isAuthenticated()) {
                return null;
            }
            String name = authentication.getName();
            return "anonymousUser".equals(name) ? null : name;
        });
        CurrentUserProvider.installAdmin(SecurityUtil::isAdmin);
        CurrentUserProvider.installEditor(SecurityUtil::isEditor);
        CurrentUserProvider.installAuthority(SecurityUtil::hasAuthority);
        CurrentUserProvider.installNickname(() -> {
            try {
                String nickname = SecurityUtil.getCurrentUser().getNickname();
                if (nickname != null && !nickname.isBlank()) {
                    return nickname;
                }
            } catch (RuntimeException e) {
                // fall back to the principal name below
            }
            return CurrentUserProvider.getCurrentUsername();
        });
    }
}