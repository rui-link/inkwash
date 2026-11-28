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
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import top.ruilink.inkwash.security.jwt.CredentialProperties;

/**
 * Java defaults, shipped YAML defaults and {@code .env.sample} must describe the
 * same installation. A third origin list in the sample (or a Java fallback
 * pointing at another port) makes deployments behave differently depending on
 * whether an environment variable happens to be set.
 */
@DisplayName("Java / YAML / .env.sample 默认值一致性")
class ConfigDefaultsAlignmentTest {

    private static final Path RESOURCES = Path.of("src/main/resources");
    private static final Path JAVA = Path.of("src/main/java/top/ruilink/inkwash");

    @Test
    @DisplayName("凭证验证码有效期默认值与 application.yaml 一致")
    void captchaExpireMinutesMatchesYaml() throws IOException {
        int yamlMinutes = Integer.parseInt(yamlScalar("auth.credential.password.captcha-expire-minutes"));
        assertEquals(yamlMinutes, new CredentialProperties().getPassword().getCaptchaExpireMinutes());
    }

    @Test
    @DisplayName("启动横幅端口回退值与 application.yaml 的 server.port 一致")
    void startupPortFallbackMatchesYaml() throws IOException {
        String source = readJava("base/config/StartupInfoListener.java");
        Matcher matcher = Pattern.compile(
            "env\\.getProperty\\(\"local\\.server\\.port\"\\s*,\\s*\"([^\"]+)\"\\)").matcher(source);
        assertTrue(matcher.find(), "StartupInfoListener 必须提供 local.server.port 的回退值");
        assertEquals(yamlScalar("server.port"), matcher.group(1));
    }

    @Test
    @DisplayName("指标应用名回退值与 application.yaml 的 spring.application.name 一致")
    void metricsAppNameFallbackMatchesYaml() throws IOException {
        String source = readJava("monitor/service/impl/MetricsServiceImpl.java");
        Matcher matcher = Pattern.compile(
            "getProperty\\(\"spring\\.application\\.name\"\\s*,\\s*\"([^\"]+)\"\\)").matcher(source);
        assertTrue(matcher.find(), "MetricsServiceImpl 必须提供 spring.application.name 的回退值");
        assertEquals(yamlScalar("spring.application.name"), matcher.group(1));
    }

    /** Reads a plain YAML scalar by its dotted path, ignoring comments and indentation. */
    private static String yamlScalar(String dottedPath) throws IOException {
        String yaml = Files.readString(RESOURCES.resolve("application.yaml"), StandardCharsets.UTF_8);
        String[] segments = dottedPath.split("\\.");
        int[] parentIndent = new int[segments.length];
        int depth = 0;
        for (String line : yaml.split("\\R")) {
            if (line.isBlank() || line.stripLeading().startsWith("#")) {
                continue;
            }
            int indent = line.length() - line.stripLeading().length();
            String trimmed = line.strip();
            int colon = trimmed.indexOf(':');
            if (colon < 0) {
                continue;
            }
            String key = trimmed.substring(0, colon).strip();
            while (depth > 0 && indent <= parentIndent[depth - 1]) {
                depth--;
            }
            if (depth >= segments.length || !segments[depth].equals(key)) {
                continue;
            }
            String value = trimmed.substring(colon + 1).strip();
            int comment = value.indexOf(" #");
            if (comment >= 0) {
                value = value.substring(0, comment).strip();
            }
            if (!value.isEmpty() && !value.startsWith("#")) {
                assertEquals(segments.length - 1, depth, "YAML 键不是叶子节点: " + dottedPath);
                return value;
            }
            parentIndent[depth++] = indent;
        }
        throw new AssertionError("application.yaml 中找不到 " + dottedPath);
    }

    private static String readJava(String relativePath) throws IOException {
        Path file = JAVA.resolve(relativePath);
        assertTrue(Files.isRegularFile(file), "缺少源文件: " + file);
        String source = Files.readString(file, StandardCharsets.UTF_8);
        assertNotNull(source);
        return source;
    }
}
