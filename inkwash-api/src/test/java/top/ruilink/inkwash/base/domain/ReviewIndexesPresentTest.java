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
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * The api hot paths ran unindexed on production-shaped data: account lookups by
 * user, per-user unread totals over the notice table, the login-audit paging by
 * user and login_time, and article side-data joins over
 * {@code cms_article_term.term_id}. This test locks the five named indexes into
 * <em>both</em> schema files (parity itself is
 * {@link top.ruilink.inkwash.base.SchemaParityTest}).
 *
 * @author Dyllon
 * @since 0.5.1
 */
class ReviewIndexesPresentTest {

    private static final Path DATABASE_DIR = Path.of("database");

    /** index name -> expected ON clause (column list, both files identical) */
    private static final Map<String, String> REQUIRED = Map.of("idx_account_user", "user_id",
        "idx_notice_recipient_read", "recipient_id, read_time", "idx_login_info_user", "user_id",
        "idx_login_info_login_time", "login_time", "idx_article_term_term", "term_id");

    @ParameterizedTest
    @ValueSource(strings = { "mysql-schema.sql", "h2-schema.sql" })
    @DisplayName("评审 P2-9 的五条索引在两侧 schema 中都已定义")
    void requiredIndexesArePresent(String schemaFile) {
        String sql = readSchema(schemaFile);
        for (Map.Entry<String, String> required : REQUIRED.entrySet()) {
            String definition = "CREATE INDEX " + required.getKey() + " ON";
            assertTrue(sql.contains(definition), () -> schemaFile + " 缺少索引定义：" + definition);
            String afterName = sql.substring(sql.indexOf(definition) + definition.length());
            String columns = afterName.substring(afterName.indexOf('(') + 1, afterName.indexOf(')')).strip();
            assertTrue(columns.replaceAll("\\s+", " ").contains(required.getValue()),
                () -> required.getKey() + " 应覆盖列 (" + required.getValue() + ")，实际为 (" + columns + ")");
        }
    }

    @Test
    @DisplayName("待索引的表确实存在于两侧 schema（防拼写漂移）")
    void indexedTablesExist() {
        for (String file : List.of("mysql-schema.sql", "h2-schema.sql")) {
            String sql = readSchema(file);
            for (String table : List.of("sys_account", "sys_notice", "mon_login_info", "cms_article_term")) {
                assertTrue(Pattern
                    .compile("CREATE TABLE (?:IF NOT EXISTS )?" + table + " \\(").matcher(sql).find(),
                    () -> file + " 缺少建表定义: " + table);
            }
        }
    }

    private static String readSchema(String file) {
        try {
            return Files.readString(DATABASE_DIR.resolve(file));
        } catch (IOException e) {
            throw new IllegalStateException("无法读取 schema 文件 database/" + file, e);
        }
    }
}
