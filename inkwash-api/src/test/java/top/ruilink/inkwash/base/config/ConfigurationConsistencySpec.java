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
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */
package top.ruilink.inkwash.base.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.AnnotatedElement;
import java.lang.reflect.Field;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.data.redis.connection.RedisConnectionFactory;

import top.ruilink.inkwash.base.consts.CacheConsts;
import top.ruilink.inkwash.base.service.impl.CaffeineCacheServiceImpl;
import top.ruilink.inkwash.base.service.impl.RedisCacheServiceImpl;
import top.ruilink.inkwash.base.support.file.config.FileStorageProperties;
import top.ruilink.inkwash.base.support.file.service.impl.LocalStorageServiceImpl;
import top.ruilink.inkwash.security.adapter.RedisQrEventBroadcaster;
import top.ruilink.inkwash.security.config.RedisQrEventConfig;

/**
 * Guards that conditional bean selectors and their property holders agree with
 * each other. Config values themselves are deployment choices and are not fixed
 * by these tests.
 */
@DisplayName("条件装配入口一致性守卫")
class ConfigurationConsistencySpec {

    @Test
    @DisplayName("cache.type 条件统一引用 CacheConsts 常量，且后端选择语义不变")
    void cacheTypeKeyHasSingleSource() throws Exception {
        Field constant = CacheConsts.class.getDeclaredField("CACHE_TYPE_PROPERTY");
        String key = (String) constant.get(null);
        assertNotNull(key);
        assertFalse(key.isBlank());

        List<ConditionalOnProperty> conditions = List.of(
            conditional(CacheConfig.class.getMethod("caffeineCacheManager")),
            conditional(CacheConfig.class.getMethod("redisCacheManager", RedisConnectionFactory.class)),
            conditional(CaffeineCacheServiceImpl.class), conditional(RedisCacheServiceImpl.class),
            conditional(RedisQrEventConfig.class), conditional(RedisQrEventBroadcaster.class));
        for (ConditionalOnProperty condition : conditions) {
            assertEquals(1, condition.name().length);
            assertEquals(key, condition.name()[0], "所有 cache.type 条件必须引用同一个常量");
        }
        // The refactor must not change backend selection semantics.
        assertEquals("caffeine", conditions.get(0).havingValue());
        assertTrue(conditions.get(0).matchIfMissing());
        assertEquals("redis", conditions.get(1).havingValue());
        assertFalse(conditions.get(1).matchIfMissing());
        assertEquals("caffeine", conditions.get(2).havingValue());
        assertTrue(conditions.get(2).matchIfMissing());
        for (int i = 3; i < conditions.size(); i++) {
            assertEquals("redis", conditions.get(i).havingValue());
            assertFalse(conditions.get(i).matchIfMissing());
        }
    }

    @Test
    @DisplayName("本地存储条件键与 FileStorageProperties 的前缀、字段和默认模式一致")
    void localStorageConditionMatchesProperties() throws Exception {
        ConfigurationProperties binding = FileStorageProperties.class.getAnnotation(ConfigurationProperties.class);
        assertNotNull(binding);
        Field mode = FileStorageProperties.class.getDeclaredField("mode");
        String expectedName = binding.prefix() + "." + mode.getName();

        ConditionalOnProperty condition = LocalStorageServiceImpl.class.getAnnotation(ConditionalOnProperty.class);
        assertNotNull(condition);
        assertEquals(1, condition.name().length);
        assertEquals(expectedName, condition.name()[0], "条件键必须来自 FileStorageProperties 的 prefix + mode 字段");
        assertEquals(new FileStorageProperties().getMode(), condition.havingValue(),
            "havingValue 必须与属性类默认模式一致");
        assertTrue(condition.matchIfMissing(), "未配置 file.storage.mode 时仍启用本地存储");
    }

    private static ConditionalOnProperty conditional(AnnotatedElement element) {
        ConditionalOnProperty condition = element.getAnnotation(ConditionalOnProperty.class);
        assertNotNull(condition, "缺少 @ConditionalOnProperty: " + element);
        return condition;
    }
}
