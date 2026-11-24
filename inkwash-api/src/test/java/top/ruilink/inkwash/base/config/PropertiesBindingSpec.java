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
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

import top.ruilink.inkwash.base.support.file.config.FileStorageProperties;
import top.ruilink.inkwash.base.support.mail.MailProperties;
import top.ruilink.inkwash.security.guard.CorsProperties;
import top.ruilink.inkwash.system.config.RegisterProperties;

/**
 * Fifteen scattered fields do not fail when a key is renamed or misspelled.
 *
 * @author Dyllon
 * @since 0.5.1
 */
class PropertiesBindingSpec {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
        .withUserConfiguration(BindingConfig.class);

    @Test
    @DisplayName("cors.* 绑定到 CorsProperties")
    void corsPropertiesBind() {
        runner
            .withPropertyValues("cors.allowed-origin=http://a.example.com,http://b.example.com",
                "cors.allowed-headers=Content-Type,Authorization", "cors.allow-credentials=false", "cors.max-age=600")
            .run(context -> {
                CorsProperties properties = context.getBean(CorsProperties.class);
                assertEquals("http://a.example.com,http://b.example.com", properties.getAllowedOrigin());
                assertEquals(List.of("Content-Type", "Authorization"), properties.getAllowedHeaders());
                assertFalse(properties.isAllowCredentials());
                assertEquals(600, properties.getMaxAge());
            });
    }

    @Test
    @DisplayName("auth.register.* 绑定到 RegisterProperties")
    void registerPropertiesBind() {
        runner.withPropertyValues("auth.register.default-group-name=Staff", "auth.register.audit=false")
            .run(context -> {
                RegisterProperties properties = context.getBean(RegisterProperties.class);
                assertEquals("Staff", properties.getDefaultGroupName());
                assertFalse(properties.isAudit());
            });
    }

    @Test
    @DisplayName("mail.* 绑定到 MailProperties")
    void mailPropertiesBind() {
        runner.withPropertyValues("mail.enabled=true", "mail.from=ops@example.com").run(context -> {
            MailProperties properties = context.getBean(MailProperties.class);
            assertTrue(properties.isEnabled());
            assertEquals("ops@example.com", properties.getFrom());
        });
    }

    @Test
    @DisplayName("file.storage.* 绑定到 FileStorageProperties（含嵌套 local）")
    void fileStoragePropertiesBind() {
        runner.withPropertyValues("file.storage.mode=local", "file.storage.local.upload-path=/srv/inkwash/uploads",
            "file.storage.local.url-prefix=/files/").run(context -> {
                FileStorageProperties properties = context.getBean(FileStorageProperties.class);
                assertEquals("local", properties.getMode());
                assertEquals("/srv/inkwash/uploads", properties.getLocal().getUploadPath());
                assertEquals("/files/", properties.getLocal().getUrlPrefix());
            });
    }

    @Test
    @DisplayName("未配置时的默认值与 shipped application.yaml 一致，避免升级即变行为")
    void defaultsMatchPreviousValueAnnotations() {
        runner.run(context -> {
            CorsProperties cors = context.getBean(CorsProperties.class);
            assertEquals("http://localhost:9089,http://localhost:9090,http://localhost:3000", cors.getAllowedOrigin());
            assertTrue(cors.isAllowCredentials());
            assertEquals(3600, cors.getMaxAge());

            RegisterProperties register = context.getBean(RegisterProperties.class);
            assertEquals("Users", register.getDefaultGroupName());
            assertTrue(register.isAudit());

            MailProperties mail = context.getBean(MailProperties.class);
            assertFalse(mail.isEnabled());
            assertEquals("", mail.getFrom());

            FileStorageProperties storage = context.getBean(FileStorageProperties.class);
            assertEquals("./uploads", storage.getLocal().getUploadPath());
            assertEquals("", storage.getLocal().getUrlPrefix());
        });
    }

    @Configuration
    @EnableConfigurationProperties({ CorsProperties.class, RegisterProperties.class, MailProperties.class,
        FileStorageProperties.class })
    static class BindingConfig {
    }
}
