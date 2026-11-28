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
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 */
package top.ruilink.inkwash.base.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.AnnotatedElement;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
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
 * Guards the configuration entry points that are declared in more than one
 * place: a condition key written as a literal in five classes, a hardcoded
 * i18n message, a dead OAuth2 section, and a condition that must agree with
 * its {@code *Properties} holder.
 */
@DisplayName("配置入口一致性守卫")
class ConfigurationConsistencySpec {

    private static final Path JAVA = Path.of("src/main/java/top/ruilink/inkwash");
    private static final Path RESOURCES = Path.of("src/main/resources");
    private static final Path ROOT = Path.of(".").toAbsolutePath().normalize();

    @Test
    @DisplayName("cache.type 只在 CacheConsts 中定义，六个条件注解引用同一常量")
    void cacheTypeKeyHasSingleSource() throws Exception {
        Field constant = CacheConsts.class.getDeclaredField("CACHE_TYPE_PROPERTY");
        String key = (String) constant.get(null);
        assertEquals("cache.type", key);
        assertTrue(readJava("base/consts/CacheConsts.java").contains("String CACHE_TYPE_PROPERTY = \"cache.type\";"));

        List<String> consumers = List.of("base/config/CacheConfig.java",
            "base/service/impl/CaffeineCacheServiceImpl.java", "base/service/impl/RedisCacheServiceImpl.java",
            "security/config/RedisQrEventConfig.java", "security/adapter/RedisQrEventBroadcaster.java");
        for (String consumer : consumers) {
            assertFalse(readJava(consumer).contains("\"cache.type\""),
                consumer + " 不得再写死 \"cache.type\" 字面量");
        }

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
    @DisplayName("LicenseInterceptor 的未授权文案走 i18n key，不再硬编码中文")
    void licenseInterceptorUsesI18nKey() throws IOException {
        String source = readJava("security/license/LicenseInterceptor.java");
        assertTrue(source.contains("LocaleUtil.getValue(\"error.license.no_license\")"),
            "未授权文案必须通过 LocaleUtil 解析");
        assertFalse(source.contains("系统未授权，请配置有效License"), "不得保留硬编码中文文案");
    }

    @Test
    @DisplayName("死配置 auth.oauth2.* 与 OAUTH2_CALLBACK_URL 全部移除，qr-login 不受影响")
    void deadOAuth2ConfigurationIsRemoved() throws IOException {
        String yaml = Files.readString(RESOURCES.resolve("application.yaml"), StandardCharsets.UTF_8);
        assertFalse(yaml.lines().anyMatch(line -> line.trim().startsWith("oauth2:")));
        assertFalse(yaml.contains("callback-base-url:"));
        assertFalse(yaml.contains("OAUTH2_CALLBACK_URL"));
        assertEquals(0, yaml.lines().filter(line -> line.trim().startsWith("captcha-error-times:")).count());
        assertEquals(1, yaml.lines().filter(line -> line.trim().startsWith("captcha-expire-minutes:")).count(),
            "auth.credential.password.captcha-expire-minutes 仍需保留");
        assertTrue(yaml.lines().anyMatch(line -> line.trim().startsWith("qr-login:")),
            "auth.qr-login.* 不是死配置，必须保留");

        String envSample = Files.readString(ROOT.resolve(".env.sample"), StandardCharsets.UTF_8);
        assertFalse(envSample.contains("OAUTH2_CALLBACK_URL"));
        assertTrue(envSample.contains("OAUTH2_GITHUB_CLIENT_ID"), "GitHub 客户端配置仍需保留");
        assertFalse(Files.exists(JAVA.resolve("security/oauth2/OAuth2Properties.java")),
            "auth.oauth2 的绑定 Bean 已无任何生产消费者");
    }

    @Test
    @DisplayName("本地存储条件注解与 FileStorageProperties 前缀/默认模式及 YAML 保持一致")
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

        List<String> yaml = Files.readAllLines(RESOURCES.resolve("application.yaml"), StandardCharsets.UTF_8);
        int fileIndex = indexOf(yaml, "file:", 0);
        int storageIndex = indexOf(yaml, "storage:", fileIndex);
        assertEquals("mode: local", yaml.get(storageIndex + 1).trim(), "shipped YAML 必须与条件注解同值");
    }

    private static ConditionalOnProperty conditional(AnnotatedElement element) {
        ConditionalOnProperty condition = element.getAnnotation(ConditionalOnProperty.class);
        assertNotNull(condition, "缺少 @ConditionalOnProperty: " + element);
        return condition;
    }

    private static String readJava(String relativePath) throws IOException {
        return Files.readString(JAVA.resolve(relativePath), StandardCharsets.UTF_8);
    }

    private static int indexOf(List<String> lines, String trimmed, int from) {
        for (int i = from; i < lines.size(); i++) {
            if (lines.get(i).trim().equals(trimmed)) {
                return i;
            }
        }
        throw new AssertionError("未找到配置行: " + trimmed);
    }
}
