package top.ruilink.inkwash.base.service.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static top.ruilink.inkwash.base.consts.CacheConsts.GENERAL_CACHE;
import static top.ruilink.inkwash.base.consts.CacheConsts.GENERAL_TTL_CACHE;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.cache.caffeine.CaffeineCacheManager;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;

import com.github.benmanes.caffeine.cache.Caffeine;

import tools.jackson.databind.json.JsonMapper;

/**
 * Cross-back-end parity: both {@code CacheService} implementations must resolve
 * their caches from {@link top.ruilink.inkwash.base.consts.CacheConsts} and apply
 * the TTL supplied by the caller identically.
 *
 * @author Dyllon
 * @since 0.5.1
 */
class CacheServiceParityTest {

    private static CaffeineCacheServiceImpl caffeine() {
        CaffeineCacheManager manager = new CaffeineCacheManager();
        manager.registerCustomCache(GENERAL_CACHE, Caffeine.newBuilder().maximumSize(100).build());
        manager.registerCustomCache(GENERAL_TTL_CACHE, Caffeine.newBuilder().maximumSize(100).build());
        return new CaffeineCacheServiceImpl(manager);
    }

    private static long remainingMillis(Instant deadline) {
        return Duration.between(Instant.now(), deadline).toMillis();
    }

    @Test
    @DisplayName("Caffeine 实现按 CacheConsts 的 general/generalTtl 名称解析缓存，不再持有私有字面量")
    void caffeineResolvesCachesByNameFromCacheConsts() {
        CaffeineCacheServiceImpl service = caffeine();
        service.putEntry("parity-key", "value", Duration.ofMinutes(1));
        assertEquals("value", service.getEntry("parity-key", String.class));

        // The implementation asks the manager for the CacheConsts name: when only
        // GENERAL_CACHE is registered, a write still needs GENERAL_TTL_CACHE and
        // fails by that exact name rather than a private literal.
        CaffeineCacheManager partialManager = new CaffeineCacheManager();
        partialManager.setCacheNames(List.of(GENERAL_CACHE));
        CaffeineCacheServiceImpl withoutTtlCache = new CaffeineCacheServiceImpl(partialManager);
        IllegalStateException failure = assertThrows(IllegalStateException.class,
            () -> withoutTtlCache.putEntry("parity-key", "value", Duration.ofMinutes(1)));
        assertTrue(failure.getMessage().contains(GENERAL_TTL_CACHE), failure.getMessage());
    }

    @Test
    @DisplayName("两个后端对 setTtl 使用同一个调用方 TTL")
    void bothBackendsApplyTheSameCallerSuppliedTtl() {
        Duration ttl = Duration.ofSeconds(30);

        CaffeineCacheServiceImpl caffeine = caffeine();
        caffeine.incrementAndGet("parity-key", 1L);
        assertTrue(caffeine.setTtl("parity-key", ttl));
        long remaining = remainingMillis(caffeine.deadlineOf("parity-key"));
        assertTrue(remaining > ttl.toMillis() - 1000 && remaining <= ttl.toMillis(),
            "Caffeine deadline must be about " + ttl.toMillis() + "ms away, was " + remaining + "ms");

        StringRedisTemplate template = mock(StringRedisTemplate.class);
        when(template.expire("parity-key", ttl)).thenReturn(true);
        RedisCacheServiceImpl redis = new RedisCacheServiceImpl(template, JsonMapper.builder().build());
        assertTrue(redis.setTtl("parity-key", ttl));
        verify(template).expire("parity-key", ttl);
    }

    @Test
    @DisplayName("两个后端对 addSetMember 使用同一个调用方 TTL")
    void bothBackendsApplyTheSameTtlToSetMembers() {
        Duration ttl = Duration.ofSeconds(30);

        CaffeineCacheServiceImpl caffeine = caffeine();
        caffeine.addSetMember("set-key", "member", ttl);
        long remaining = remainingMillis(caffeine.deadlineOf("set-key"));
        assertTrue(remaining > ttl.toMillis() - 1000 && remaining <= ttl.toMillis(),
            "Caffeine set TTL must be about " + ttl.toMillis() + "ms, was " + remaining + "ms");

        StringRedisTemplate template = mock(StringRedisTemplate.class);
        RedisCacheServiceImpl redis = new RedisCacheServiceImpl(template, JsonMapper.builder().build());
        redis.addSetMember("set-key", "member", ttl);
        verify(template).execute(any(RedisScript.class), eq(List.of("set-key")), eq("member"),
            eq(String.valueOf(ttl.toMillis())));
    }
}
