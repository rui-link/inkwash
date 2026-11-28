package top.ruilink.inkwash.base.provider;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import top.ruilink.inkwash.base.exception.BusinessException;

/**
 * Locks the install seam of {@code CurrentUserProvider}: the installed lookup
 * bundle feeds all eight getters, and the uninstalled state falls back to
 * anonymous defaults.
 *
 * @author Dyllon
 * @since 0.5.1
 */
@DisplayName("CurrentUserProvider 装配 seam 单元测试")
class CurrentUserProviderTest {

    @AfterEach
    void tearDown() {
        CurrentUserProvider.install(null);
    }

    @Test
    @DisplayName("install 后所有窄口按 lookup 委派")
    void installDelegatesAllEightGetters() {
        CurrentUserProvider.install(new CurrentUserLookup(
            () -> 7L,
            () -> 7L,
            () -> "dyllon",
            () -> true,
            () -> true,
            () -> false,
            authority -> "cms:article:review".equals(authority),
            () -> "dyllon-nick"));

        assertEquals(7L, CurrentUserProvider.getCurrentUserIdOrNull());
        assertEquals(7L, CurrentUserProvider.getCurrentUserId());
        assertEquals("dyllon", CurrentUserProvider.getCurrentUsername());
        assertTrue(CurrentUserProvider.isAuthenticated());
        assertTrue(CurrentUserProvider.isAdmin());
        assertFalse(CurrentUserProvider.isEditor());
        assertTrue(CurrentUserProvider.hasAuthority("cms:article:review"));
        assertFalse(CurrentUserProvider.hasAuthority("cms:article:delete"));
        assertEquals("dyllon-nick", CurrentUserProvider.getCurrentNickname());
    }

    @Test
    @DisplayName("未装配时按匿名处理，不抛异常")
    void uninstalledLookupFallsBackToAnonymous() {
        assertNull(CurrentUserProvider.getCurrentUserIdOrNull());
        assertNull(CurrentUserProvider.getCurrentUsername());
        assertFalse(CurrentUserProvider.isAuthenticated());
        assertFalse(CurrentUserProvider.isAdmin());
        assertFalse(CurrentUserProvider.isEditor());
        assertFalse(CurrentUserProvider.hasAuthority("cms:article:review"));
        assertNull(CurrentUserProvider.getCurrentNickname());

        assertThrows(BusinessException.class, () -> CurrentUserProvider.getCurrentUserId());
    }

    @Test
    @DisplayName("部分缺省的 lookup 组件按匿名处理")
    void partialLookupComponentsFallBackToAnonymousDefaults() {
        CurrentUserProvider.install(new CurrentUserLookup(null, null, null, null, null, null, null, null));

        assertNull(CurrentUserProvider.getCurrentUserIdOrNull());
        assertNull(CurrentUserProvider.getCurrentUsername());
        assertFalse(CurrentUserProvider.isAuthenticated());
        assertFalse(CurrentUserProvider.isAdmin());
        assertFalse(CurrentUserProvider.hasAuthority("cms:article:review"));
        assertFalse(CurrentUserProvider.isEditor());
        assertNull(CurrentUserProvider.getCurrentNickname());

        assertThrows(BusinessException.class, () -> CurrentUserProvider.getCurrentUserId());
    }
}
