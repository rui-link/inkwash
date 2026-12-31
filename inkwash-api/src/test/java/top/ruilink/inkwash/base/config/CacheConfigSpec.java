package top.ruilink.inkwash.base.config;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static top.ruilink.inkwash.base.consts.CacheConsts.MENU_TREE_CACHE;
import static top.ruilink.inkwash.base.consts.CacheConsts.ROLE_PERMISSIONS_CACHE;
import static top.ruilink.inkwash.base.consts.CacheConsts.SENSITIVE_WORDS_CACHE;
import static top.ruilink.inkwash.base.consts.CacheConsts.USER_PERMISSIONS_CACHE;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.NoSuchBeanDefinitionException;
import org.springframework.beans.factory.support.AbstractBeanDefinition;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.cache.caffeine.CaffeineCacheManager;
import org.springframework.cache.transaction.TransactionAwareCacheDecorator;
import org.springframework.data.redis.cache.RedisCache;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.connection.RedisConnectionFactory;

import top.ruilink.inkwash.system.api.view.MenuTreeView;

import java.util.List;

/**
 * Cache configuration tests verifying exclusive backend selection and menu tree
 * serialization.
 *
 * @author Dyllon
 * @since 0.5.1
 */
class CacheConfigSpec {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
        .withUserConfiguration(CacheConfig.class);

    @Test
    void caffeineIsTheOnlyBackendWhenCacheTypeIsCaffeine() {
        runner.withPropertyValues("cache.type=caffeine").run(context -> {
            assertEquals(CaffeineCacheManager.class, context.getBean(CacheManager.class).getClass());
            assertThrows(NoSuchBeanDefinitionException.class, () -> context.getBean("redisCacheManager"));
        });
    }

    @Test
    void caffeineIsTheOnlyBackendWhenCacheTypeIsMissing() {
        runner.run(context -> {
            assertEquals(CaffeineCacheManager.class, context.getBean(CacheManager.class).getClass());
            assertThrows(NoSuchBeanDefinitionException.class, () -> context.getBean("redisCacheManager"));
        });
    }

    @Test
    void redisIsTheOnlyPrimaryBackendWhenCacheTypeIsRedis() {
        runner.withBean(RedisConnectionFactory.class, () -> mock(RedisConnectionFactory.class))
            .withPropertyValues("cache.type=redis").run(context -> {
                assertEquals(RedisCacheManager.class, context.getBean(CacheManager.class).getClass());
                assertThrows(NoSuchBeanDefinitionException.class, () -> context.getBean("caffeineCacheManager"));
                Object definition = context.getBeanFactory().getBeanDefinition("redisCacheManager");
                assertTrue(((AbstractBeanDefinition) definition).isPrimary(), "redisCacheManager must be @Primary");
            });
    }

    @Test
    void redisMenuTreeCacheCanSerializeMenuTreeView() {
        runner.withBean(RedisConnectionFactory.class, () -> mock(RedisConnectionFactory.class))
            .withPropertyValues("cache.type=redis").run(context -> {
                RedisCacheManager manager = context.getBean(RedisCacheManager.class);
                RedisCacheConfiguration menuTreeConfig = redisCacheConfig(manager, MENU_TREE_CACHE);
                assertTrue(menuTreeConfig != null, "menuTree cache must be registered on redis cache manager");
                assertDoesNotThrow(
                    () -> menuTreeConfig.getValueSerializationPair().getWriter().write(new MenuTreeView()),
                    "menuTree cache must not use JDK serialization (MenuTreeView is not Serializable)");
            });
    }

    @Test
    void redisSensitiveWordsCacheRoundTripsTheWordList() {
        runner.withBean(RedisConnectionFactory.class, () -> mock(RedisConnectionFactory.class))
            .withPropertyValues("cache.type=redis").run(context -> {
                RedisCacheConfiguration config = redisCacheConfig(context.getBean(RedisCacheManager.class),
                    SENSITIVE_WORDS_CACHE);
                assertTrue(config != null, "sensitiveWords cache must be registered on redis cache manager");
                var pair = config.getValueSerializationPair();
                var bytes = pair.getWriter().write(List.of("以德报怨", "敏感词"));
                assertEquals(List.of("以德报怨", "敏感词"), pair.getReader().read(bytes),
                    "sensitiveWords cache must store only JSON-round-trippable values");
            });
    }

    @Test
    void caffeineGeneralCachesAreExplicitlyRegisteredAndBounded() {
        // The generic CacheService programmatically keys arbitrary inputs (stolen
        // tokens, usernames...) into "general"/"generalTtl".
        runner.withPropertyValues("cache.type=caffeine").run(context -> {
            CaffeineCacheManager manager = context.getBean(CaffeineCacheManager.class);
            for (String name : new String[] { "general", "generalTtl" }) {
                Cache cache = manager.getCache(name);
                assertTrue(cache != null, name + " cache must be reachable");
                var nativeCache = (com.github.benmanes.caffeine.cache.Cache<?, ?>) cache.getNativeCache();
                assertTrue(nativeCache.policy().eviction().isPresent(), name + " must declare a maximumSize bound");
            }
            // general holds recomputable counters etc.
            Cache general = manager.getCache("general");
            var generalNative = (com.github.benmanes.caffeine.cache.Cache<?, ?>) general.getNativeCache();
            assertTrue(generalNative.policy().expireAfterWrite().isPresent(),
                "general must declare a fallback expireAfterWrite");
        });
    }

    @Test
    void redisEveryCacheKeepsTheJsonValueSerializer() {
        // per-cache TTL overrides must be derived from the configured
        // RedisCacheConfiguration, never from defaultCacheConfig().
        runner.withBean(RedisConnectionFactory.class, () -> mock(RedisConnectionFactory.class))
            .withPropertyValues("cache.type=redis").run(context -> {
                RedisCacheManager manager = context.getBean(RedisCacheManager.class);
                for (String name : new String[] { USER_PERMISSIONS_CACHE, ROLE_PERMISSIONS_CACHE, SENSITIVE_WORDS_CACHE,
                    MENU_TREE_CACHE }) {
                    RedisCacheConfiguration config = redisCacheConfig(manager, name);
                    assertTrue(config != null, name + " cache must be registered on redis cache manager");
                    assertDoesNotThrow(() -> config.getValueSerializationPair().getWriter().write(new Object()),
                        name + " must keep the JSON serializer configured on the manager");
                }
            });
    }

    private static RedisCacheConfiguration redisCacheConfig(RedisCacheManager manager, String name) {
        Cache cache = manager.getCache(name);
        if (cache instanceof TransactionAwareCacheDecorator decorator) {
            cache = decorator.getTargetCache();
        }
        if (cache instanceof RedisCache redisCache) {
            return redisCache.getCacheConfiguration();
        }
        return null;
    }
}