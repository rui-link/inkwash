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

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Guards the single database initialization entry point. */
class DatabaseInitializerTest {

    private static final Path RESOURCES = Path.of("src/main/resources");
    private static final Path JAVA = Path.of("src/main/java/top/ruilink/inkwash");

    @Test
    @DisplayName("dev/prod YAML 不再声明无效的 spring.sql.init.*")
    void profileYamlDoesNotDeclareSqlInit() throws IOException {
        for (String file : List.of("application-dev.yaml", "application-prod.yaml")) {
            String yaml = Files.readString(RESOURCES.resolve(file), StandardCharsets.UTF_8);
            assertFalse(yaml.lines().anyMatch(line -> line.trim().startsWith("sql:")), file);
            assertFalse(yaml.contains("spring.sql.init"), file);
            assertFalse(yaml.lines().anyMatch(line -> line.trim().startsWith("init:")), file);
            assertFalse(yaml.lines().anyMatch(line -> line.trim().startsWith("mode: never")), file);
        }
    }

    @Test
    @DisplayName("DatabaseInitializer 明示自己是唯一初始化入口")
    void initializerDocumentsSoleEntryPoint() throws IOException {
        String source = Files.readString(JAVA.resolve("base/config/DatabaseInitializer.java"), StandardCharsets.UTF_8);
        assertTrue(source.contains("Sole database initialization entry point"));
        assertTrue(source.contains("spring.sql.init.*"));
    }
}
