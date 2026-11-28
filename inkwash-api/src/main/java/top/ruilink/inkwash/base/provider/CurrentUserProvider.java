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
package top.ruilink.inkwash.base.provider;

import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import java.util.function.Supplier;

import top.ruilink.inkwash.base.exception.BusinessException;

/**
 * Access to the identity of the caller, for platform code that must not depend
 * on {@code security}.
 *
 * <p>
 * {@code FileUploadServiceImpl} (namespaces stored files by uploader) and
 * {@code DataMaskSerializer} (self-view exemption) both need the current user
 * id, but both live in {@code base}, which the design document forbids from
 * depending on an upper layer. They used to call {@code SecurityUtil} directly,
 * inverting the dependency (ISS-048).
 *
 * <p>
 * The direction is now inverted: {@code base} declares this abstraction plus the
 * {@link CurrentUserLookup} bundle, and the {@code security} layer installs one
 * implementation at startup via {@link #install(CurrentUserLookup)}. Platform
 * code calls the eight narrow getters only.
 *
 * <p>
 * Spring Security itself is a framework dependency and stays behind the
 * installed suppliers; only the project's own {@code security} types stay out of
 * {@code base}.
 *
 * @author Dyllon
 * @since 0.5.1
 */
public final class CurrentUserProvider {

    private static volatile CurrentUserLookup lookup;

    private CurrentUserProvider() {
    }

    /**
     * Installs the current identity bundle.
     *
     * <p>
     * Called once by the {@code security} module so that {@code base} never has
     * to import it. Passing {@code null} restores the anonymous default.
     *
     * @param lookup the identity suppliers, never {@code null} in production
     */
    public static void install(CurrentUserLookup lookup) {
        CurrentUserProvider.lookup = lookup;
    }

    /**
     * @return the current user id, or {@code null} when nobody is authenticated or
     *         no provider is installed
     */
    public static Long getCurrentUserIdOrNull() {
        CurrentUserLookup installed = lookup;
        Supplier<Long> supplier = installed == null ? null : installed.currentUserIdOrNull();
        return supplier == null ? null : supplier.get();
    }

    /**
     * @return {@code true} when an authenticated principal is present
     */
    public static boolean isAuthenticated() {
        CurrentUserLookup installed = lookup;
        BooleanSupplier supplier = installed == null ? null : installed.authenticated();
        return supplier != null && supplier.getAsBoolean();
    }

    /**
     * @return the principal name of the authenticated caller, or {@code null} when
     *         nobody is authenticated or the request is anonymous
     */
    public static String getCurrentUsername() {
        CurrentUserLookup installed = lookup;
        Supplier<String> supplier = installed == null ? null : installed.currentUsername();
        return supplier == null ? null : supplier.get();
    }

    /**
     * @return {@code true} when the caller carries the admin role, {@code false}
     *         when nobody is authenticated or no provider is installed
     */
    public static boolean isAdmin() {
        CurrentUserLookup installed = lookup;
        BooleanSupplier supplier = installed == null ? null : installed.admin();
        return supplier != null && supplier.getAsBoolean();
    }

    /**
     * @return {@code true} when the caller carries {@code authority}, {@code false}
     *         when nobody is authenticated or no provider is installed
     */
    public static boolean hasAuthority(String authority) {
        CurrentUserLookup installed = lookup;
        Predicate<String> tester = installed == null ? null : installed.hasAuthority();
        return tester != null && tester.test(authority);
    }

    /**
     * @return {@code true} when the caller carries the editor role, {@code false}
     *         when nobody is authenticated or no provider is installed
     */
    public static boolean isEditor() {
        CurrentUserLookup installed = lookup;
        BooleanSupplier supplier = installed == null ? null : installed.editor();
        return supplier != null && supplier.getAsBoolean();
    }

    /**
     * @return the current user id, always non-null when a required lookup is
     *         active
     * @throws BusinessException when no {@link #install(CurrentUserLookup) install}
     *                           has been registered
     */
    public static Long getCurrentUserId() {
        CurrentUserLookup installed = lookup;
        Supplier<Long> supplier = installed == null ? null : installed.currentUserId();
        if (supplier == null) {
            throw new BusinessException("error.auth.current_user_unavailable");
        }
        return supplier.get();
    }

    /**
     * @return the current user's nickname, or the username fallback resolved by
     *         the installed nickname source when no nickname was found
     */
    public static String getCurrentNickname() {
        CurrentUserLookup installed = lookup;
        Supplier<String> supplier = installed == null ? null : installed.currentNickname();
        return supplier == null ? null : supplier.get();
    }
}