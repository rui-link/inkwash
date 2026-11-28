package top.ruilink.inkwash.base.provider;

import top.ruilink.inkwash.security.adapter.SecurityUtil;

/**
 * Test-only wiring that mirrors {@code CurrentUserProviderAdapter} so
 * SecurityContext-based tests exercise the same identity source as production.
 */
public final class CurrentUserProviderTestSupport {

    private CurrentUserProviderTestSupport() {
    }

    public static void installFromSecurityUtil() {
        CurrentUserProvider.install(new CurrentUserLookup(
            SecurityUtil::getCurrentUserIdOrNull,
            SecurityUtil::getCurrentUserId,
            SecurityUtil::getCurrentUsername,
            SecurityUtil::isAuthenticated,
            SecurityUtil::isAdmin,
            SecurityUtil::isEditor,
            SecurityUtil::hasAuthority,
            SecurityUtil::getCurrentNickname));
    }

    public static void reset() {
        CurrentUserProvider.install(null);
    }
}
