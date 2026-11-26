package top.ruilink.inkwash.base.provider;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import top.ruilink.inkwash.security.adapter.SecurityUtil;

/**
 * Test-only wiring that mirrors {@code CurrentUserProviderInstaller} so
 * SecurityContext-based tests exercise the same identity source as production.
 */
public final class CurrentUserProviderTestSupport {

    private CurrentUserProviderTestSupport() {
    }

    public static void installFromSecurityUtil() {
        CurrentUserProvider.initial(SecurityUtil::getCurrentUserIdOrNull);
        CurrentUserProvider.initRequiredUserId(SecurityUtil::getCurrentUserId);
        CurrentUserProvider.initUsername(() -> {
            Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
            if (authentication == null || !authentication.isAuthenticated()) {
                return null;
            }
            String name = authentication.getName();
            return "anonymousUser".equals(name) ? null : name;
        });
        CurrentUserProvider.initAdmin(SecurityUtil::isAdmin);
        CurrentUserProvider.initEditor(SecurityUtil::isEditor);
        CurrentUserProvider.initAuthority(SecurityUtil::hasAuthority);
        CurrentUserProvider.initNickname(() -> {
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

    public static void reset() {
        CurrentUserProvider.initial(null);
        CurrentUserProvider.initRequiredUserId(null);
        CurrentUserProvider.initUsername(null);
        CurrentUserProvider.initAdmin(null);
        CurrentUserProvider.initEditor(null);
        CurrentUserProvider.initAuthority(null);
        CurrentUserProvider.initNickname(null);
    }
}
