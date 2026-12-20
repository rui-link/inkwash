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
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */
package top.ruilink.inkwash.security.config;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import top.ruilink.inkwash.security.guard.CorsProperties;

/**
 * The same property is the CORS allowlist and the CSRF Origin allowlist.
 * {@code OriginCheckCsrfFilter#originAllowed} skips any entry containing
 * {@code *}, so {@link CorsConfig#rejectWildcardOrigins()} turns a wildcard
 * into a startup failure.
 */
@DisplayName("CORS/CSRF 白名单不得含通配符")
class CorsWildcardGuardTest {

    /**
     * Builds a CorsConfig with the given raw property value, bypassing the Spring
     * container.
     */
    private static CorsConfig configWith(String raw) throws Exception {
        CorsProperties properties = new CorsProperties();
        properties.setAllowedOrigin(raw);
        return new CorsConfig(properties);
    }

    @Test
    @DisplayName("含通配符时启动即失败")
    void wildcardIsRejected() throws Exception {
        CorsConfig config = configWith("http://localhost:9089, *");

        IllegalStateException e = assertThrows(IllegalStateException.class, config::rejectWildcardOrigins,
            "含 '*' 必须启动失败");
        assertTrue(e.getMessage().contains("*"), e.getMessage());
        assertTrue(e.getMessage().contains("CSRF"), "错误信息应说明该配置同时承担 CSRF 白名单职责");
    }

    @Test
    @DisplayName("各种通配符写法都被拦截")
    void allWildcardFormsAreRejected() throws Exception {
        for (String raw : List.of("*", "http://*.example.com", "https://localhost:*/", " * ", "http://a.com,*")) {
            CorsConfig config = configWith(raw);
            assertThrows(IllegalStateException.class, config::rejectWildcardOrigins, "应拦截: " + raw);
        }
    }

    @Test
    @DisplayName("精确来源列表通过校验")
    void exactOriginsPass() throws Exception {
        CorsConfig config = configWith(
            "http://localhost:9089,http://localhost:9090,http://localhost:9088,https://cms.example.com");

        assertDoesNotThrow(config::rejectWildcardOrigins);
        assertEquals(4, config.getAllowedOrigins().size());
    }

    @Test
    @DisplayName("空配置不报错（由 parseOrigins 过滤空项）")
    void emptyConfigPasses() throws Exception {
        CorsConfig config = configWith("");
        assertDoesNotThrow(config::rejectWildcardOrigins);
        assertTrue(config.getAllowedOrigins().isEmpty());
    }

}