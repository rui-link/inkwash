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
        CurrentUserProvider.install(SecurityUtil::getCurrentUserIdOrNull);
        CurrentUserProvider.installRequiredUserId(SecurityUtil::getCurrentUserId);
        CurrentUserProvider.installUsername(() -> {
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

    public static void reset() {
        CurrentUserProvider.install(null);
        CurrentUserProvider.installRequiredUserId(null);
        CurrentUserProvider.installUsername(null);
        CurrentUserProvider.installAdmin(null);
        CurrentUserProvider.installEditor(null);
        CurrentUserProvider.installAuthority(null);
        CurrentUserProvider.installNickname(null);
    }
}
