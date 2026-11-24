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

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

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
 * The direction is now inverted: {@code base} declares this abstraction, and
 * the {@code security} layer installs an implementation at startup. This
 * mirrors how {@link top.ruilink.inkwash.base.support.i18n.LocaleUtil} is wired — a static holder fed by a Spring
 * bean from the owning module.
 *
 * <p>
 * Spring Security itself is a framework dependency, not a project-layer one, so
 * reading {@code SecurityContextHolder} from {@code base} does not reintroduce
 * the coupling; only the project's own {@code security} types stay out.
 *
 * @author Dyllon
 * @since 0.5.1
 */
public final class CurrentUserProvider {

    private static volatile java.util.function.Supplier<Long> userIdSupplier;

    private static volatile java.util.function.Supplier<String> usernameSupplier;

    private static volatile java.util.function.BooleanSupplier adminSupplier;

    private static volatile java.util.function.Predicate<String> authoritySupplier;

    private static volatile java.util.function.Supplier<Long> requiredUserIdSupplier;

    private static volatile java.util.function.BooleanSupplier editorSupplier;

    private static volatile java.util.function.Supplier<String> nicknameSupplier;

    private CurrentUserProvider() {
    }

    /**
     * Installs the supplier used by {@link #getCurrentUserIdOrNull()}.
     *
     * <p>
     * Called once by the {@code security} module so that {@code base} never has to
     * import it. Passing {@code null} restores the anonymous default.
     */
    public static void install(java.util.function.Supplier<Long> supplier) {
        userIdSupplier = supplier;
    }

    /**
     * Installs the supplier used by {@link #getCurrentUsername()}.
     *
     * <p>
     * Passing {@code null} restores the anonymous default.
     */
    public static void installUsername(java.util.function.Supplier<String> supplier) {
        usernameSupplier = supplier;
    }

    /**
     * Installs the predicate used by {@link #isAdmin()}.
     *
     * <p>
     * Passing {@code null} restores the anonymous default.
     */
    public static void installAdmin(java.util.function.BooleanSupplier supplier) {
        adminSupplier = supplier;
    }

    /**
     * Installs the tester used by {@link #hasAuthority(String)}.
     *
     * <p>
     * Passing {@code null} restores the anonymous default.
     */
    public static void installAuthority(java.util.function.Predicate<String> tester) {
        authoritySupplier = tester;
    }

    /**
     * @return the current user id, or {@code null} when nobody is authenticated or
     *         no provider is installed
     */
    public static Long getCurrentUserIdOrNull() {
        java.util.function.Supplier<Long> supplier = userIdSupplier;
        return supplier == null ? null : supplier.get();
    }

    /**
     * @return {@code true} when an authenticated principal is present
     */
    public static boolean isAuthenticated() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication != null && authentication.isAuthenticated();
    }

    /**
     * @return the principal name of the authenticated caller, or {@code null} when
     *         nobody is authenticated or the request is anonymous
     */
    public static String getCurrentUsername() {
        java.util.function.Supplier<String> supplier = usernameSupplier;
        return supplier == null ? null : supplier.get();
    }

    /**
     * @return {@code true} when the caller carries the admin role, {@code false}
     *         when nobody is authenticated or no provider is installed
     */
    public static boolean isAdmin() {
        java.util.function.BooleanSupplier supplier = adminSupplier;
        return supplier != null && supplier.getAsBoolean();
    }

    /**
     * @return {@code true} when the caller carries {@code authority}, {@code false}
     *         when nobody is authenticated or no provider is installed
     */
    public static boolean hasAuthority(String authority) {
        java.util.function.Predicate<String> tester = authoritySupplier;
        return tester != null && tester.test(authority);
    }

    /** {@code base} 必须显式安装，无 provider 时抛出 {@link BusinessException} */
    public static void installRequiredUserId(java.util.function.Supplier<Long> supplier) {
        requiredUserIdSupplier = supplier;
    }

    /**
     * @return the current user id, always non-null when a required installer is active
     * @throws BusinessException when no {@link #installRequiredUserId} supplier has been registered
     */
    public static Long getCurrentUserId() {
        java.util.function.Supplier<Long> supplier = requiredUserIdSupplier;
        if (supplier == null) {
            throw new BusinessException("error.auth.current_user_unavailable");
        }
        return supplier.get();
    }

    /** {@code base} 必须显式安装，无 provider 时回退到匿名 */
    public static void installEditor(java.util.function.BooleanSupplier supplier) {
        editorSupplier = supplier;
    }

    /**
     * @return {@code true} when the caller carries the editor role, {@code false}
     *         when nobody is authenticated or no provider is installed
     */
    public static boolean isEditor() {
        java.util.function.BooleanSupplier supplier = editorSupplier;
        if (supplier == null) {
            return false;
        }
        return supplier.getAsBoolean();
    }

    /** {@code base} 必须显式安装，无 provider 时回退到用户名 */
    public static void installNickname(java.util.function.Supplier<String> supplier) {
        nicknameSupplier = supplier;
    }

    /**
     * @return the current user's nickname, or {@code CurrentUserProvider.getCurrentUsername()}
     *         when no nickname installer is active
     */
    public static String getCurrentNickname() {
        java.util.function.Supplier<String> supplier = nicknameSupplier;
        if (supplier != null) {
            try {
                String nickname = supplier.get();
                if (nickname != null) {
                    return nickname;
                }
            } catch (RuntimeException e) {
                // fall back to the principal name
            }
        }
        return getCurrentUsername();
    }
}