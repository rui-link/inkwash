package top.ruilink.inkwash.security.service.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import io.jsonwebtoken.Claims;
import top.ruilink.inkwash.base.enums.AuthType;
import top.ruilink.inkwash.base.exception.BusinessException;
import top.ruilink.inkwash.base.service.CacheService;
import top.ruilink.inkwash.security.adapter.SysUserDetails;
import top.ruilink.inkwash.security.adapter.SysUserDetailsService;
import top.ruilink.inkwash.base.api.view.AccountView;
import top.ruilink.inkwash.security.jwt.JwtTokenConfig;
import top.ruilink.inkwash.security.jwt.JwtTokenProvider;
import top.ruilink.inkwash.system.domain.SysAccount;
import top.ruilink.inkwash.system.domain.SysUser;

/**
 * Token pair issuance, refresh rotation, reuse detection, and blacklist unit
 * tests.
 *
 * @author Dyllon
 * @since 0.5.1
 */
@ExtendWith(MockitoExtension.class)
class TokenServiceImplTest {

    @Mock
    private JwtTokenProvider jwtTokenProvider;

    @Mock
    private JwtTokenConfig jwtConfig;

    @Mock
    private SysUserDetailsService userDetailsService;

    @Mock
    private org.springframework.beans.factory.ObjectProvider<SysUserDetailsService> userDetailsServiceProvider;

    @Mock
    private CacheService cacheService;

    @InjectMocks
    private TokenServiceImpl tokenServiceImpl;

    private Map<String, Object> cacheStore;

    @BeforeEach
    void wireProviderToDetailsService() {
        // TokenServiceImpl 拆环后经 ObjectProvider 懒解析用户细节服务
        lenient().when(userDetailsServiceProvider.getObject()).thenReturn(userDetailsService);
    }

    private void setupCacheSimulation() {
        cacheStore = new HashMap<>();
        lenient().doAnswer(inv -> cacheStore.containsKey(inv.getArgument(0, String.class))).when(cacheService)
            .hasKey(anyString());
        lenient().doAnswer(inv -> {
            cacheStore.put(inv.getArgument(0, String.class), inv.getArgument(1));
            return null;
        }).when(cacheService).put(anyString(), any(), any(Duration.class));
        lenient().when(cacheService.putIfAbsent(anyString(), any(), any(Duration.class))).thenAnswer(inv -> {
            String key = inv.getArgument(0, String.class);
            if (cacheStore.containsKey(key)) {
                return false;
            }
            cacheStore.put(key, inv.getArgument(1));
            return true;
        });
        lenient().doAnswer(inv -> {
            cacheStore.remove(inv.getArgument(0, String.class));
            return null;
        }).when(cacheService).evict(anyString());
        lenient().when(cacheService.get(anyString()))
            .thenAnswer(inv -> cacheStore.get(inv.getArgument(0, String.class)));
        lenient().doAnswer(inv -> {
            String key = inv.getArgument(0, String.class);
            @SuppressWarnings("unchecked")
            java.util.Set<String> set = (java.util.Set<String>) cacheStore.computeIfAbsent(key,
                k -> new java.util.LinkedHashSet<String>());
            set.add(inv.getArgument(1, String.class));
            return null;
        }).when(cacheService).sAdd(anyString(), anyString(), any(Duration.class));
        lenient().when(cacheService.sMembers(anyString())).thenAnswer(inv -> {
            Object stored = cacheStore.get(inv.getArgument(0, String.class));
            return stored instanceof java.util.Set<?> set ? new java.util.LinkedHashSet<Object>(set)
                : new java.util.LinkedHashSet<String>();
        });
        lenient().when(jwtConfig.getAccessExpireTime()).thenReturn(86400000L);
    }

    private SysUserDetails createUserDetails(Long userId, String identity) {
        SysUser user = new SysUser();
        user.setId(userId);
        SysAccount account = new SysAccount();
        account.setAuthType(AuthType.PASSWORD);
        account.setIdentity(identity);
        return new SysUserDetails(user, account, List.of());
    }

    private Claims mockClaims(String subject, String jti, String fam) {
        Claims claims = mock(Claims.class);
        lenient().when(claims.getSubject()).thenReturn(subject);
        lenient().when(claims.get("jti", String.class)).thenReturn(jti);
        lenient().when(claims.get("fam", String.class)).thenReturn(fam);
        return claims;
    }

    @Nested
    @DisplayName("Generate Tokens Tests")
    class GenerateTokensTests {

        @Test
        @DisplayName("Generate tokens returns AccountView with correct fields")
        void generateTokens_ReturnsAccountView() {
            SysUserDetails userDetails = createUserDetails(1L, "testuser");
            when(userDetailsService.loadUserByUsername("1:testuser")).thenReturn(userDetails);
            when(jwtTokenProvider.generateAccessToken(eq(userDetails), anyString())).thenReturn("access-token");
            when(jwtTokenProvider.generateRefreshToken(eq("1:testuser"), anyString(), anyString()))
                .thenReturn("refresh-token-123");
            lenient().when(jwtConfig.getAccessExpireTime()).thenReturn(86400000L);

            AccountView result = tokenServiceImpl.generateTokens(1L, "testuser", 1);

            assertEquals(1L, result.getUserId());
            assertEquals("access-token:refresh-token-123", result.getCredential());
            assertEquals("1:testuser", result.getIdentity());
            assertNotNull(result.getExpireTime());
        }

        @Test
        @DisplayName("generateTokens 登记 family 与 active-jti 索引；revokeAllForUser 全量吊销（P2-8）")
        void generateTokens_RegistersIndexes_thenRevokeAll_revokesAll() {
            setupCacheSimulation();
            lenient().when(jwtConfig.getRefreshExpireTime()).thenReturn(3600000L);
            SysUserDetails userDetails = createUserDetails(1L, "testuser");
            when(userDetailsService.loadUserByUsername("1:testuser")).thenReturn(userDetails);
            org.mockito.ArgumentCaptor<String> jtiCaptor = org.mockito.ArgumentCaptor.forClass(String.class);
            when(jwtTokenProvider.generateAccessToken(eq(userDetails), jtiCaptor.capture())).thenReturn("access-token");
            when(jwtTokenProvider.generateRefreshToken(eq("1:testuser"), anyString(), anyString()))
                .thenReturn("refresh-token");

            tokenServiceImpl.generateTokens(1L, "testuser", 1);

            String jti = jtiCaptor.getValue();
            org.junit.jupiter.api.Assertions.assertNotNull(jti, "access token 的 jti 必须由服务生成并登记");
            // 家族与 jti 同源：refresh token 的 fam/jti 即 access jti
            verify(jwtTokenProvider).generateRefreshToken("1:testuser", jti, jti);

            @SuppressWarnings("unchecked")
            java.util.Set<String> fams = (java.util.Set<String>) cacheStore.get("jwt:user-fams:1");
            org.junit.jupiter.api.Assertions.assertTrue(fams != null && fams.contains(jti),
                "family 索引 jwt:user-fams:{userId} 必须登记该用户的家族");
            @SuppressWarnings("unchecked")
            java.util.Set<String> jtis = (java.util.Set<String>) cacheStore.get("jwt:active-jti:1");
            org.junit.jupiter.api.Assertions.assertTrue(jtis != null && jtis.contains(jti),
                "active-jti 索引 jwt:active-jti:{userId} 必须登记 access jti");

            // 管理员按用户全量吊销：家族 + 活跃 jti 全部封
            tokenServiceImpl.revokeAllForUser(1L);
            org.junit.jupiter.api.Assertions.assertNotNull(cacheStore.get("jwt:revoked:" + jti), "每个家族必须进入吊销名单");
            org.junit.jupiter.api.Assertions.assertNotNull(cacheStore.get("jwt:revoked-jti:" + jti),
                "每个活跃 jti 必须进入吊销名单");
            assertTrue(tokenServiceImpl.isAccessJtiRevoked(1L, jti));
        }

        @Test
        @DisplayName("revokeAllForUser 吊销后 isTokenRevoked 对 access jti 命中（P2-8）")
        void isTokenRevoked_RevokedJti_ReturnsTrue() {
            setupCacheSimulation();
            Claims claims = mockClaims("1:testuser", "jti-9", "fam-9");
            when(jwtTokenProvider.parseToken("access-token-9")).thenReturn(claims);
            cacheStore.put("jwt:revoked-jti:jti-9", true);

            assertTrue(tokenServiceImpl.isTokenRevoked("access-token-9"));
        }
    }

    @Nested
    @DisplayName("Refresh Tokens Tests")
    class RefreshTokensTests {

        @Test
        @DisplayName("Refresh tokens succeeds with valid token")
        void refreshTokens_Success() {
            setupCacheSimulation();
            String refreshToken = "test-refresh-token";
            Claims claims = mockClaims("1:testuser", "jti-1", "fam-1");
            SysUserDetails userDetails = createUserDetails(1L, "testuser");

            when(jwtTokenProvider.validateToken(refreshToken)).thenReturn(true);
            when(jwtTokenProvider.parseToken(refreshToken)).thenReturn(claims);
            when(userDetailsService.loadUserByUsername("1:testuser")).thenReturn(userDetails);
            when(jwtTokenProvider.generateAccessToken(eq(userDetails), anyString())).thenReturn("new-access");
            when(jwtTokenProvider.generateRefreshToken(eq("1:testuser"), anyString(), eq("fam-1")))
                .thenReturn("new-refresh");

            AccountView result = tokenServiceImpl.refreshTokens(refreshToken);

            assertEquals("new-access:new-refresh", result.getCredential());
        }

        @Test
        @DisplayName("Refresh with invalid token throws exception")
        void refreshTokens_InvalidToken_Throws() {
            String refreshToken = "invalid-token";
            when(jwtTokenProvider.validateToken(refreshToken)).thenReturn(false);

            BusinessException ex = assertThrows(BusinessException.class,
                () -> tokenServiceImpl.refreshTokens(refreshToken));
            assertEquals("error.auth.refresh_invalid", ex.getMessageKey());
        }

        @Test
        @DisplayName("Refresh with missing JTI or FAM throws exception")
        void refreshTokens_MissingJtiOrFam_Throws() {
            String refreshToken = "test-refresh-token";
            Claims claims = mockClaims("1:testuser", null, "fam-1");

            when(jwtTokenProvider.validateToken(refreshToken)).thenReturn(true);
            when(jwtTokenProvider.parseToken(refreshToken)).thenReturn(claims);

            BusinessException ex = assertThrows(BusinessException.class,
                () -> tokenServiceImpl.refreshTokens(refreshToken));
            assertEquals("error.auth.refresh_malformed", ex.getMessageKey());
        }

        @Test
        @DisplayName("Refresh with revoked family throws exception")
        void refreshTokens_RevokedFamily_Throws() {
            setupCacheSimulation();
            String refreshToken = "test-refresh-token";
            Claims claims1 = mockClaims("1:testuser", "jti-1", "fam-1");
            Claims claims2 = mockClaims("1:testuser", "jti-1", "fam-1");
            Claims claims3 = mockClaims("1:testuser", "jti-2", "fam-1");
            SysUserDetails userDetails = createUserDetails(1L, "testuser");

            when(jwtTokenProvider.validateToken(refreshToken)).thenReturn(true);
            when(jwtTokenProvider.parseToken(refreshToken)).thenReturn(claims1, claims2, claims3);
            when(userDetailsService.loadUserByUsername("1:testuser")).thenReturn(userDetails);
            when(jwtTokenProvider.generateAccessToken(eq(userDetails), anyString())).thenReturn("new-access");
            when(jwtTokenProvider.generateRefreshToken(eq("1:testuser"), anyString(), eq("fam-1")))
                .thenReturn("new-refresh");

            tokenServiceImpl.refreshTokens(refreshToken);

            BusinessException reuseEx = assertThrows(BusinessException.class,
                () -> tokenServiceImpl.refreshTokens(refreshToken));
            assertEquals("error.auth.token_reuse_detected", reuseEx.getMessageKey());

            BusinessException ex = assertThrows(BusinessException.class,
                () -> tokenServiceImpl.refreshTokens(refreshToken));
            assertEquals("error.auth.token_expired", ex.getMessageKey());
        }

        @Test
        @DisplayName("Refresh with reused JTI throws and revokes family")
        void refreshTokens_ReusedJti_Throws_And_RevokesFamily() {
            setupCacheSimulation();
            String refreshToken = "test-refresh-token";
            Claims claims1 = mockClaims("1:testuser", "jti-1", "fam-1");
            Claims claims2 = mockClaims("1:testuser", "jti-1", "fam-1");
            Claims claims3 = mockClaims("1:testuser", "jti-2", "fam-1");
            SysUserDetails userDetails = createUserDetails(1L, "testuser");

            when(jwtTokenProvider.validateToken(refreshToken)).thenReturn(true);
            when(jwtTokenProvider.parseToken(refreshToken)).thenReturn(claims1, claims2, claims3);
            when(userDetailsService.loadUserByUsername("1:testuser")).thenReturn(userDetails);
            when(jwtTokenProvider.generateAccessToken(eq(userDetails), anyString())).thenReturn("new-access");
            when(jwtTokenProvider.generateRefreshToken(eq("1:testuser"), anyString(), eq("fam-1")))
                .thenReturn("new-refresh");

            AccountView result = tokenServiceImpl.refreshTokens(refreshToken);
            assertEquals("new-access:new-refresh", result.getCredential());

            BusinessException ex2 = assertThrows(BusinessException.class,
                () -> tokenServiceImpl.refreshTokens(refreshToken));
            assertEquals("error.auth.token_reuse_detected", ex2.getMessageKey());

            BusinessException ex3 = assertThrows(BusinessException.class,
                () -> tokenServiceImpl.refreshTokens(refreshToken));
            assertEquals("error.auth.token_expired", ex3.getMessageKey());
        }

        @Test
        @DisplayName("并发双请求同一刷新令牌：CAS 恰好一次成功，输者撤销令牌家族")
        void refreshTokens_ConcurrentReplay_WinnerOnly_SecondRevokesFamily() {
            setupCacheSimulation();
            String refreshToken = "test-refresh-token";
            Claims claims = mockClaims("1:testuser", "jti-1", "fam-1");
            SysUserDetails userDetails = createUserDetails(1L, "testuser");

            when(jwtTokenProvider.validateToken(refreshToken)).thenReturn(true);
            when(jwtTokenProvider.parseToken(refreshToken)).thenReturn(claims);
            when(userDetailsService.loadUserByUsername("1:testuser")).thenReturn(userDetails);
            when(jwtTokenProvider.generateAccessToken(eq(userDetails), anyString())).thenReturn("new-access");
            when(jwtTokenProvider.generateRefreshToken(eq("1:testuser"), anyString(), eq("fam-1")))
                .thenReturn("new-refresh");

            // 模拟竞态窗口：两个请求都发生在任一方写入 jwt:consumed 之前，
            // hasKey(parser) 全部返回 false，谁能推进完全由 putIfAbsent 的原子 CAS 决定。
            lenient().when(cacheService.hasKey(anyString())).thenReturn(false);
            lenient().when(cacheService.putIfAbsent(eq("jwt:consumed:jti-1"), eq("fam-1"), any(Duration.class)))
                .thenReturn(true, false);

            AccountView first = tokenServiceImpl.refreshTokens(refreshToken);
            assertEquals("new-access:new-refresh", first.getCredential());

            BusinessException loser = assertThrows(BusinessException.class,
                () -> tokenServiceImpl.refreshTokens(refreshToken));
            assertEquals("error.auth.token_reuse_detected", loser.getMessageKey());

            // 输者必须撤销整个令牌家族，被盗令牌不得继续换新
            verify(cacheService).put(eq("jwt:revoked:fam-1"), any(), any(Duration.class));
        }

        @Test
        @DisplayName("refresh reuse revokes access tokens issued in the family")
        void refreshTokens_Reuse_RevokesFamilyAccessTokens() {
            setupCacheSimulation();
            String refreshToken = "test-refresh-token";
            Claims claims = mockClaims("1:testuser", "jti-1", "fam-1");
            SysUserDetails userDetails = createUserDetails(1L, "testuser");

            when(jwtTokenProvider.validateToken(refreshToken)).thenReturn(true);
            when(jwtTokenProvider.parseToken(refreshToken)).thenReturn(claims);
            when(userDetailsService.loadUserByUsername("1:testuser")).thenReturn(userDetails);
            org.mockito.ArgumentCaptor<String> jtiCaptor = org.mockito.ArgumentCaptor.forClass(String.class);
            when(jwtTokenProvider.generateAccessToken(eq(userDetails), jtiCaptor.capture())).thenReturn("new-access");
            when(jwtTokenProvider.generateRefreshToken(eq("1:testuser"), anyString(), eq("fam-1")))
                .thenReturn("new-refresh");

            AccountView result = tokenServiceImpl.refreshTokens(refreshToken);
            assertEquals("new-access:new-refresh", result.getCredential());
            String accessJti = jtiCaptor.getValue();
            Claims accessClaims = mockClaims("1:testuser", accessJti, "fam-1");
            when(jwtTokenProvider.parseToken("new-access")).thenReturn(accessClaims);
            assertFalse(tokenServiceImpl.isTokenRevoked("new-access"));

            BusinessException ex = assertThrows(BusinessException.class,
                () -> tokenServiceImpl.refreshTokens(refreshToken));
            assertEquals("error.auth.token_reuse_detected", ex.getMessageKey());
            assertTrue(tokenServiceImpl.isTokenRevoked("new-access"));
        }
    }

    @Nested
    @DisplayName("Revoke Family Tests")
    class RevokeFamilyTests {

        @Test
        @DisplayName("按刷新令牌撤销整个令牌家族")
        void revokeFamily_AddsRevokedKey() {
            setupCacheSimulation();
            lenient().when(jwtConfig.getRefreshExpireTime()).thenReturn(3600000L);
            Claims claims = org.mockito.Mockito.mock(Claims.class);
            when(claims.get("fam", String.class)).thenReturn("fam-1");
            when(jwtTokenProvider.parseToken("refresh-token")).thenReturn(claims);

            tokenServiceImpl.revokeFamily("refresh-token");

            verify(cacheService).put(eq("jwt:revoked:fam-1"), eq(true), any(Duration.class));
        }

        @Test
        @DisplayName("劣质/失效刷新令牌撤销家族时静默忽略")
        void revokeFamily_Malformed_DoesNotThrow() {
            when(jwtTokenProvider.parseToken("bad-token")).thenThrow(new RuntimeException("bad jwt"));

            assertDoesNotThrow(() -> tokenServiceImpl.revokeFamily("bad-token"));

            verify(cacheService, never()).put(anyString(), any(), any(Duration.class));
        }
    }

    @Nested
    @DisplayName("Revoke Token Tests")
    class RevokeTokenTests {

        @Test
        @DisplayName("Revoke null token does nothing")
        void revokeToken_Null_DoesNothing() {
            tokenServiceImpl.revokeToken(null);
        }

        @Test
        @DisplayName("Revoke valid token adds to blacklist")
        void revokeToken_Valid_AddsToBlacklist() {
            setupCacheSimulation();
            String token = "test-token";
            Claims claims = mock(Claims.class);
            when(claims.getExpiration()).thenReturn(new Date(System.currentTimeMillis() + 100000));

            when(jwtTokenProvider.extractUserId(token)).thenReturn(1L);
            when(jwtTokenProvider.parseToken(token)).thenReturn(claims);

            tokenServiceImpl.revokeToken(token);

            assertTrue(tokenServiceImpl.isTokenRevoked(token));
        }
    }

    @Nested
    @DisplayName("Is Token Revoked Tests")
    class IsTokenRevokedTests {

        @Test
        @DisplayName("Token not in blacklist returns false")
        void isTokenRevoked_NotInBlacklist_ReturnsFalse() {
            setupCacheSimulation();
            assertFalse(tokenServiceImpl.isTokenRevoked("unknown-token"));
        }

        @Test
        @DisplayName("Expired blacklisted token is auto-removed and returns false")
        void isTokenRevoked_Expired_RemovesAndReturnsFalse() {
            setupCacheSimulation();
            String token = "test-token";
            Claims claims = mock(Claims.class);
            when(claims.getExpiration()).thenReturn(new Date(System.currentTimeMillis() - 100000));

            when(jwtTokenProvider.extractUserId(token)).thenReturn(1L);
            when(jwtTokenProvider.parseToken(token)).thenReturn(claims);

            tokenServiceImpl.revokeToken(token);

            assertFalse(tokenServiceImpl.isTokenRevoked(token));
        }
    }

    @Nested
    @DisplayName("Extract UserId Tests")
    class ExtractUserIdTests {

        @Test
        @DisplayName("Extract userId delegates to provider")
        void extractUserId_DelegatesToProvider() {
            String token = "test-token";
            when(jwtTokenProvider.extractUserId(token)).thenReturn(42L);

            assertEquals(42L, tokenServiceImpl.extractUserId(token));
        }
    }
}
