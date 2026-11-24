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
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * Module dependency guard required by the architecture decomposition plan
 * (design doc 3.7 / tasks D1~D9). Each rule scans the {@code import} statements
 * of {@code src/main/java/top/ruilink/inkwash/<module>} and fails naming every
 * offender, so a future pull request regressing a forbidden edge lights up the
 * build instead of quietly eroding the layer map.
 *
 * <p>
 * Because the violation is a compile-time edge, this is a source text test
 * (same choice as {@code BaseLayerBoundaryTest}); framework dependencies such
 * as Spring Security are irrelevant here since rules match only project
 * packages.
 *
 * <p>
 * The former {@code system} → {@code security} edge through a fully qualified
 * {@code TokenService} reference (which an import-statement ban alone would
 * miss) has been removed: {@code PasswordResetServiceImpl} now revokes via
 * {@code base.provider.TokenRevocationProvider}, implemented in
 * {@code security.adapter}. {@code security.adapter} registering components
 * reading {@code system} domains remains an accepted adapter-layer
 * documentation item.
 *
 * @author Dyllon
 * @since 0.5.1
 */
@DisplayName("模块依赖守卫（架构分层规则）")
class ModuleDependencyGuardTest {

    private static final Path SRC = Path.of("src/main/java/top/ruilink/inkwash");

    /** Exact import lines that a module is explicitly allowed to keep. */
    private static final Map<String, Set<String>> ALLOWED_IMPORTS = Map.of(
        "cms", Set.of("import top.ruilink.inkwash.security.guard.XssUtil;"));

    @ParameterizedTest(name = "{0} 不得 import 禁止的上层/同级模块（应 0 处）")
    @CsvSource({
        // module | forbidden prefixes (project packages)
        "base, top.ruilink.inkwash.security;top.ruilink.inkwash.system;top.ruilink.inkwash.monitor;top.ruilink.inkwash.cms",
        "system, top.ruilink.inkwash.security",
        "monitor, top.ruilink.inkwash.security;top.ruilink.inkwash.system;top.ruilink.inkwash.cms",
        "cms, top.ruilink.inkwash.security",
        "security, top.ruilink.inkwash.monitor;top.ruilink.inkwash.cms" })
    @DisplayName("lower modules must not import upper or sideways dependencies")
    void forbiddenImportIsAbsent(String module, String forbiddenJoined) throws IOException {
        List<String> forbidden = List.of(forbiddenJoined.split(";"));
        List<String> offenders = new ArrayList<>();

        Path root = SRC.resolve(module);
        assertTrue(Files.isDirectory(root), () -> "module source dir missing: " + root);

        Set<String> allowed = ALLOWED_IMPORTS.getOrDefault(module, Set.of());

        try (Stream<Path> files = Files.walk(root)) {
            for (Path p : files.filter(f -> f.toString().endsWith(".java")).toList()) {
                String src = Files.readString(p, StandardCharsets.UTF_8);
                for (String line : src.split("\r?\n")) {
                    String trimmed = line.trim();
                    if (!trimmed.startsWith("import ")) {
                        continue;
                    }
                    if (allowed.contains(trimmed)) {
                        continue;
                    }
                    for (String pkg : forbidden) {
                        if (trimmed.contains(pkg)) {
                            offenders.add(p.getFileName() + " -> " + trimmed);
                        }
                    }
                }
            }
        }

        assertTrue(offenders.isEmpty(), () -> module + " 层残留违禁依赖（应改端口/窄口或下沉）：\n" + String.join("\n", offenders));
    }
}
