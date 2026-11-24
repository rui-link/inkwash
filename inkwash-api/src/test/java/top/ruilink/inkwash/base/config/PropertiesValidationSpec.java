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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.BeanWrapperImpl;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

import top.ruilink.inkwash.monitor.config.InvokeInfoProperties;
import top.ruilink.inkwash.security.jwt.CredentialProperties;
import top.ruilink.inkwash.security.jwt.JwtProperties;
import top.ruilink.inkwash.security.license.LicenseProperties;

/**
 * Configuration properties must fail fast: an operator who typo-ed a limit or
 * left a required value blank should see a startup error, not a silently
 * degraded runtime.
 *
 * @author Dyllon
 * @since 0.5.1
 */
class PropertiesValidationSpec {

    private static final Validator VALIDATOR = Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    @DisplayName("JWT 密钥短于 HS384 要求时被 @Size 拒绝")
    void jwtSecretShorterThanAlgorithmMinimumIsRejected() {
        JwtProperties config = new JwtProperties();
        config.setSecret("a".repeat(JwtProperties.MIN_SECRET_BYTES - 1));

        Set<String> paths = pathsOf(VALIDATOR.validate(config));

        assertTrue(paths.contains("secret"), "短密钥必须在绑定阶段被拒绝，实际违规：" + paths);
    }

    @Test
    @DisplayName("JWT 密钥达到最小长度时通过校验")
    void jwtSecretAtMinimumLengthPasses() {
        JwtProperties config = new JwtProperties();
        config.setSecret("a".repeat(JwtProperties.MIN_SECRET_BYTES));

        assertTrue(VALIDATOR.validate(config).isEmpty());
    }

    @Test
    @DisplayName("License 缓存 TTL 与排除路径不能为空")
    void licenseCacheTtlAndExcludedPathsAreValidated() {
        LicenseProperties config = new LicenseProperties();
        config.setCacheTtlMinutes(0L);
        config.setExcludedPaths(List.of());

        Set<String> paths = pathsOf(VALIDATOR.validate(config));

        assertTrue(paths.contains("cacheTtlMinutes"), "cache-ttl-minutes 必须为正数，实际违规：" + paths);
        assertTrue(paths.contains("excludedPaths"), "excluded-paths 不能为空，实际违规：" + paths);
    }

    @Test
    @DisplayName("验证码与密码策略的分钟数、次数必须为正")
    void credentialLimitsArePositive() {
        CredentialProperties config = new CredentialProperties();
        config.setSmsExpireMinutes(0);
        config.setEmailExpireMinutes(-1);
        config.getPassword().setMaxErrorTimes(0);
        config.getPassword().setLockMinutes(0);
        config.getPassword().setCaptchaTriggerTimes(0);
        config.getPassword().setCaptchaExpireMinutes(0);

        Set<String> paths = pathsOf(VALIDATOR.validate(config));

        assertTrue(paths.contains("smsExpireMinutes"), "实际违规：" + paths);
        assertTrue(paths.contains("emailExpireMinutes"), "实际违规：" + paths);
        assertTrue(paths.contains("password.maxErrorTimes"), "嵌套属性也要校验，实际违规：" + paths);
        assertTrue(paths.contains("password.lockMinutes"), "实际违规：" + paths);
        assertTrue(paths.contains("password.captchaTriggerTimes"), "实际违规：" + paths);
        assertTrue(paths.contains("password.captchaExpireMinutes"), "实际违规：" + paths);
    }

    @Test
    @DisplayName("线程池容量非法时拒绝启动")
    void executorPoolSizesArePositive() {
        InvokeInfoProperties config = new InvokeInfoProperties();
        config.setCorePoolSize(0);
        config.setMaxPoolSize(0);
        config.setQueueCapacity(0);

        Set<String> paths = pathsOf(VALIDATOR.validate(config));

        assertTrue(paths.contains("corePoolSize"), "实际违规：" + paths);
        assertTrue(paths.contains("maxPoolSize"), "实际违规：" + paths);
        assertTrue(paths.contains("queueCapacity"), "实际违规：" + paths);
    }

    @Test
    @DisplayName("@Validated 生效：绑定非法配置时上下文启动失败")
    void invalidBindingFailsStartup() {
        new ApplicationContextRunner().withUserConfiguration(LicenseBinding.class)
            .withPropertyValues("license.cache-ttl-minutes=0").run(context -> {
                assertNotNull(context.getStartupFailure(), "cache-ttl-minutes=0 必须在启动期失败");
                assertTrue(rootMessage(context.getStartupFailure()).contains("cacheTtlMinutes"),
                    "启动失败信息应指出违规属性，实际：" + rootMessage(context.getStartupFailure()));
            });
    }

    @Test
    @DisplayName("默认合法配置可以通过启动期校验")
    void defaultBindingStarts() {
        new ApplicationContextRunner().withUserConfiguration(LicenseBinding.class)
            .run(context -> assertNull(context.getStartupFailure()));
    }

    @Test
    @DisplayName("license 公钥只有 application.yaml 一个事实源，prod 不再用空值覆盖")
    void licensePublicKeyHasSingleSource() throws IOException {
        Path resources = Path.of("src/main/resources");

        List<String> prod = Files.readAllLines(resources.resolve("application-prod.yaml"), StandardCharsets.UTF_8);
        assertFalse(prod.stream().anyMatch(PropertiesValidationSpec::declaresPublicKey),
            "application-prod.yaml 不得再声明 public-key；空默认值会把 base 中的公钥覆盖成空串");

        List<String> base = Files.readAllLines(resources.resolve("application.yaml"), StandardCharsets.UTF_8);
        assertTrue(
            base.stream()
                .anyMatch(line -> line.trim().startsWith("public-key:")
                    && line.contains("${LICENSE_PUBLIC_KEY:") && !line.trim().endsWith(":}")),
            "application.yaml 必须保留带内置默认值的 license.public-key，同时允许环境变量覆盖");
    }

    @Test
    @DisplayName("license.public-key 绑定到 LicenseProperties，与旧 @Value 入口合并")
    void licensePublicKeyBindsIntoProperties() {
        new ApplicationContextRunner().withUserConfiguration(LicenseBinding.class)
            .withPropertyValues("license.public-key=test-public-key").run(context -> {
                LicenseProperties properties = context.getBean(LicenseProperties.class);
                assertEquals("test-public-key", new BeanWrapperImpl(properties).getPropertyValue("publicKey"),
                    "license section 必须通过 LicenseProperties 单入口读取公钥");
                assertEquals("test-public-key", properties.getPublicKey());
            });
    }

    private static boolean declaresPublicKey(String line) {
        String trimmed = line.trim();
        return !trimmed.startsWith("#") && trimmed.startsWith("public-key:");
    }

    private static Set<String> pathsOf(Set<? extends ConstraintViolation<?>> violations) {
        return violations.stream().map(v -> v.getPropertyPath().toString()).collect(Collectors.toSet());
    }

    private static String rootMessage(Throwable failure) {
        Throwable current = failure;
        while (current.getCause() != null) {
            current = current.getCause();
        }
        return current.getMessage() == null ? "" : current.getMessage();
    }

    @Configuration
    @EnableConfigurationProperties(LicenseProperties.class)
    static class LicenseBinding {
    }
}
