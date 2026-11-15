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
package top.ruilink.inkwash.security.config;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

/**
 * The prod profile must ship the HttpOnly cookie channel with {@code Secure}
 * enabled.
 *
 * @author Dyllon
 * @since 0.5.1
 */
@DisplayName("prod 配置的 cookie 走 Secure，不做低标准默认")
class AuthCookieProdSecureTest {

    @Test
    @DisplayName("application-prod.yaml 的 auth.cookie.secure 必须为 true（不加低标准默认）")
    void prodCookieSecureTrue() throws Exception {
        ClassPathResource resource = new ClassPathResource("application-prod.yaml");
        assertTrue(resource.exists(), "找不到 application-prod.yaml");

        String yaml = new String(resource.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        List<String> secureLines = yaml.lines().map(String::trim)
            // 只看未注释、以 secure: 开头的映射行（prod 的 auth.cookie.secure 只有一处）
            .filter(line -> line.startsWith("secure:")).toList();

        assertFalse(secureLines.isEmpty(), "application-prod.yaml 必须显式配置 auth.cookie.secure");
        assertTrue(secureLines.stream().allMatch("secure: true"::equals),
            "prod profile 不得把 auth.cookie.secure 置 false：实际值 " + secureLines);
    }
}
