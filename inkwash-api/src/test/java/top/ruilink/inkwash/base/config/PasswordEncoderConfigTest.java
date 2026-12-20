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
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Constructor;
import java.lang.reflect.Parameter;
import java.util.Arrays;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Lazy;
import org.springframework.security.crypto.password.PasswordEncoder;

import top.ruilink.inkwash.base.support.crypto.CryptoUtil;
import top.ruilink.inkwash.security.config.SecurityConfig;

/** Guards the standalone PasswordEncoder wiring that keeps the context acyclic. */
class PasswordEncoderConfigTest {

    @Test
    @DisplayName("PasswordEncoderConfig 独立提供 BCrypt cost=12")
    void providesBcryptCost12() {
        try (AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext(
            PasswordEncoderConfig.class)) {
            PasswordEncoder encoder = context.getBean(PasswordEncoder.class);
            String hash = encoder.encode("Super99*");
            assertTrue(hash.startsWith("$2a$12$"));
            assertTrue(encoder.matches("Super99*", hash));
            assertFalse(encoder.matches("wrong", hash));
        }
    }

    @Test
    @DisplayName("CryptoUtil 不再用 @Lazy 掩盖环，SecurityConfig 不再声明 PasswordEncoder")
    void noLazyWorkaroundAndNoEncoderInSecurityConfig() {
        Constructor<CryptoUtil> constructor = Arrays.stream(CryptoUtil.class.getDeclaredConstructors())
            .map(c -> (Constructor<CryptoUtil>) c)
            .findFirst()
            .orElseThrow();
        assertFalse(constructor.isAnnotationPresent(Lazy.class), "CryptoUtil 构造器不应带 @Lazy");
        for (Parameter parameter : constructor.getParameters()) {
            assertFalse(parameter.isAnnotationPresent(Lazy.class), "CryptoUtil 参数不应带 @Lazy");
        }

        boolean declaresEncoder = Arrays.stream(SecurityConfig.class.getDeclaredMethods())
            .anyMatch(method -> PasswordEncoder.class.isAssignableFrom(method.getReturnType())
                && method.isAnnotationPresent(Bean.class));
        assertFalse(declaresEncoder, "PasswordEncoder 应由独立配置类提供，而非 SecurityConfig");
        assertEquals(1, Arrays.stream(PasswordEncoderConfig.class.getDeclaredMethods())
            .filter(method -> PasswordEncoder.class.isAssignableFrom(method.getReturnType())
                && method.isAnnotationPresent(Bean.class))
            .count());
    }
}
