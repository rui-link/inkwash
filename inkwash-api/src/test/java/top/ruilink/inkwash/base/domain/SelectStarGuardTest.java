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
package top.ruilink.inkwash.base.domain;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Source-text guard banning {@code SELECT *} in MyBatis annotation SQL (review
 * 2026-11-15, nice to have 11): a wildcard select silently changes shape when a
 * column is added, so every query must list its columns explicitly — the same
 * choice {@link top.ruilink.inkwash.base.domain} guards already make for schema
 * parity. Same source-text technique as {@code ModuleDependencyGuardTest}.
 *
 * <p>
 * The pattern matches {@code SELECT * FROM} and {@code SELECT alias.* FROM} but
 * not {@code SELECT COUNT(*) FROM} (no whitespace before the star).
 *
 * @author Dyllon
 * @since 0.5.1
 */
@DisplayName("MyBatis 注解 SQL 禁用 SELECT *（nice 11）")
class SelectStarGuardTest {

    private static final Path SRC = Path.of("src/main/java/top/ruilink/inkwash");

    /**
     * {@code SELECT * FROM} / {@code SELECT t.* FROM}; not
     * {@code SELECT COUNT(*) FROM}.
     */
    private static final Pattern SELECT_STAR = Pattern.compile("(?i)\\bSELECT\\s+[\\w.]*\\*\\s+FROM\\b");

    @Test
    @DisplayName("主代码注解 SQL 中的 SELECT * 应为 0 处")
    void noSelectStarInAnnotationSql() throws IOException {
        List<String> offenders = new ArrayList<>();

        try (Stream<Path> files = Files.walk(SRC)) {
            for (Path p : files.filter(f -> f.toString().endsWith(".java")).toList()) {
                String src = Files.readString(p, StandardCharsets.UTF_8);
                String[] lines = src.split("\r?\n");
                for (int i = 0; i < lines.length; i++) {
                    if (SELECT_STAR.matcher(lines[i]).find()) {
                        offenders.add(SRC.relativize(p) + ":" + (i + 1) + "  " + lines[i].trim());
                    }
                }
            }
        }

        assertTrue(offenders.isEmpty(),
            () -> "发现 " + offenders.size() + " 处 SELECT *，应改为显式列名：\n" + String.join("\n", offenders));
    }
}
