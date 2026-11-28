package top.ruilink.inkwash.security.service.token;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static top.ruilink.inkwash.base.consts.CacheConsts.GENERAL_CACHE;
import static top.ruilink.inkwash.base.consts.CacheConsts.GENERAL_TTL_CACHE;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.cache.caffeine.CaffeineCacheManager;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;

import com.github.benmanes.caffeine.cache.Caffeine;

import tools.jackson.databind.json.JsonMapper;

import top.ruilink.inkwash.base.service.CacheService;
import top.ruilink.inkwash.base.service.impl.CaffeineCacheServiceImpl;
import top.ruilink.inkwash.base.service.impl.RedisCacheServiceImpl;
import top.ruilink.inkwash.security.jwt.JwtProperties;

/**
 * TokenStateProtocol 令牌状态协议缝的单元测试（架构评审 item 5）。
 *
 * <p>
 * 用真实 Caffeine {@code CacheService} 实现 + 录记录制装饰器双重断言 key、
 * TTL floor 与 CAS 语义；Redis 后端像 {@code CacheServiceParityTest} 那样用
 * {@code StringRedisTemplate} mock 验证 TTL 传递一致。
 * </p>
 */
@DisplayName("令牌状态协议缝：jwt 状态 key / TTL / CAS 单一事实源")
class TokenStateProtocolTest {

    private static final long REFRESH_TTL_FLOOR_MILLIS = Duration.ofHours(1).toMillis();
    private static final long ACCESS_TTL_FLOOR_MILLIS = Duration.ofMinutes(5).toMillis();

    private RecordingCacheService cache;
    private TokenStateProtocol protocol;

    @BeforeEach
    void setUp() {
        CacheService delegate = new CaffeineCacheServiceImpl(caffeineManager());
        this.cache = new RecordingCacheService(delegate);
        this.protocol = new TokenStateProtocol(this.cache, tinyProperties());
    }

    @Test
    @DisplayName("refresh/access 追踪写入带 TTL floor：refresh ≥1h，access-JTI ≥5m")
    void trackingWritesUseFlooredTtls() {
        protocol.trackFamily(7L, "fam-1");
        protocol.trackAccessJti(7L, "jti-1");
        protocol.trackFamilyAccessJtis("fam-1", "jti-1");

        assertEquals(REFRESH_TTL_FLOOR_MILLIS, ttlOf("jwt:user-fams:7").toMillis());
        assertEquals(REFRESH_TTL_FLOOR_MILLIS, ttlOf("jwt:fam-access-jtis:fam-1").toMillis());
        assertEquals(ACCESS_TTL_FLOOR_MILLIS, ttlOf("jwt:active-jti:7").toMillis());
    }

    @Test
    @DisplayName("黑名单写入剩余正寿命，过期时不写入")
    void blacklistUsesRemainingPositiveTtl() {
        long futureExpiration = System.currentTimeMillis() + 60_000L;
        protocol.blacklistAccessToken("tok-1", futureExpiration);
        Duration ttl = ttlOf("jwt:blacklist:tok-1");
        assertNotNull(ttl);
        long remaining = Duration.between(Instant.now(), Instant.ofEpochMilli(futureExpiration)).toMillis();
        assertTrue(ttl.toMillis() > 0, "黑名单 TTL 必须是剩余正寿命");
        assertTrue(ttl.toMillis() <= remaining + 1_000L, "黑名单 TTL 不得超过剩余寿命");
        assertTrue(ttl.toMillis() >= remaining - 1_000L, "黑名单 TTL 不得低于剩余寿命窗口");

        protocol.blacklistAccessToken("tok-2", System.currentTimeMillis() - 1_000L);
        assertNull(ttlOf("jwt:blacklist:tok-2"));
    }

    @Test
    @DisplayName("tryConsumeRefresh：CAS 赢家成功，同一 jti 二次调用吊销家族")
    void tryConsumeRefreshSecondCallerLosesAndRevokesFamily() {
        protocol.trackFamilyAccessJtis("fam-1", "jti-2");

        assertTrue(protocol.tryConsumeRefresh("jti-1", "fam-1"));
        assertFalse(protocol.tryConsumeRefresh("jti-1", "fam-1"));

        assertTrue(protocol.isFamilyRevoked("fam-1"));
        assertFalse(cache.containsKey("jwt:consumed:jti-1"));
        assertTrue(protocol.isJtiRevoked("jti-2"));
    }

    @Test
    @DisplayName("Redis 后端收到协议计算出的 TTL，与 Caffeine 后端一致")
    void redisBackendReceivesTheTtlFromTokenStateProtocol() {
        StringRedisTemplate template = mock(StringRedisTemplate.class);
        RedisCacheServiceImpl redis = new RedisCacheServiceImpl(template, JsonMapper.builder().build());
        TokenStateProtocol redisProtocol = new TokenStateProtocol(redis, tinyProperties());

        redisProtocol.trackFamilyAccessJtis("fam-9", "jti-9");

        verify(template).execute(any(RedisScript.class), eq(List.of("jwt:fam-access-jtis:fam-9")), eq("jti-9"),
            eq(String.valueOf(REFRESH_TTL_FLOOR_MILLIS)));
    }

    @Test
    @DisplayName("协议独占全部 jwt: 状态 key")
    void tokenStateKeysAreCentralized() {
        protocol.trackFamily(7L, "fam-7");
        protocol.trackAccessJti(7L, "jti-7");
        protocol.trackFamilyAccessJtis("fam-7", "jti-7");
        protocol.revokeUserTokens(7L);

        assertTrue(cache.containsKey("jwt:user-fams:7"));
        assertTrue(cache.containsKey("jwt:active-jti:7"));
        assertTrue(cache.containsKey("jwt:fam-access-jtis:fam-7"));
        assertTrue(cache.containsKey("jwt:revoked:fam-7"));
        assertTrue(cache.containsKey("jwt:revoked-jti:jti-7"));

        // CAS 赢家写入消费标记后，jwt:consumed:{jti} 必须存在
        assertTrue(protocol.tryConsumeRefresh("jti-8", "fam-7"));
        assertTrue(cache.containsKey("jwt:consumed:jti-8"));

        assertFalse(cache.containsKey("jwt:consumed:jti-7"));
    }

    private static CaffeineCacheManager caffeineManager() {
        CaffeineCacheManager manager = new CaffeineCacheManager();
        manager.registerCustomCache(GENERAL_CACHE, Caffeine.newBuilder().maximumSize(100).build());
        manager.registerCustomCache(GENERAL_TTL_CACHE, Caffeine.newBuilder().maximumSize(100).build());
        return manager;
    }

    private static JwtProperties tinyProperties() {
        JwtProperties properties = new JwtProperties();
        // 故意把 TTL 调到极小值，验证协议内的 floor 兜底生效
        properties.setAccessExpireTime(1_000L);
        properties.setRefreshExpireTime(1_000L);
        return properties;
    }

    private Duration ttlOf(String key) {
        return cache.ttlOf(key);
    }

    /**
     * Recording decorator around the real Caffeine back-end: same semantics, but
     * records the TTL handed to {@code put} / winning {@code putIfAbsent}.
     */
    private static final class RecordingCacheService implements CacheService {

        private final CacheService delegate;
        private final ConcurrentHashMap<String, Duration> putTtls = new ConcurrentHashMap<>();

        RecordingCacheService(CacheService delegate) {
            this.delegate = delegate;
        }

        Duration ttlOf(String key) {
            return putTtls.get(key);
        }

        @Override
        public void putEntry(String key, Object value, Duration ttl) {
            putTtls.put(key, ttl);
            delegate.putEntry(key, value, ttl);
        }

        @Override
        public boolean putIfAbsent(String key, Object value, Duration ttl) {
            boolean inserted = delegate.putIfAbsent(key, value, ttl);
            if (inserted) {
                putTtls.put(key, ttl);
            }
            return inserted;
        }

        @Override
        public <T> T getEntry(String key, Class<T> type) {
            return delegate.getEntry(key, type);
        }

        @Override
        public void delete(String key) {
            delegate.delete(key);
        }

        @Override
        public <T> T getAndRemove(String key, Class<T> type) {
            return delegate.getAndRemove(key, type);
        }

        @Override
        public boolean containsKey(String key) {
            return delegate.containsKey(key);
        }

        @Override
        public void incrementAndGet(String key, long delta) {
            delegate.incrementAndGet(key, delta);
        }

        @Override
        public boolean setTtl(String key, Duration ttl) {
            return delegate.setTtl(key, ttl);
        }

        @Override
        public Long getLongValue(String key) {
            return delegate.getLongValue(key);
        }

        @Override
        public void addSetMember(String key, String value, Duration ttl) {
            putTtls.put(key, ttl);
            delegate.addSetMember(key, value, ttl);
        }

        @Override
        public Set<String> getSetMembers(String key) {
            return delegate.getSetMembers(key);
        }
    }
}
