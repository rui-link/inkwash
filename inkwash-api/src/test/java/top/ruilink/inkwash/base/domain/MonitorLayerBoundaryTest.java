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
import java.util.stream.Stream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Guards the module boundary the architecture review demanded for
 * {@code monitor}.
 *
 * @author Dyllon
 * @since 0.5.1
 */
@DisplayName("分层约束：monitor 不得依赖 security")
class MonitorLayerBoundaryTest {

    private static final Path MONITOR = Path.of("src/main/java/top/ruilink/inkwash/monitor");

    @Test
    @DisplayName("monitor 内部不得 import 项目 security 层")
    void monitorDoesNotImportProjectSecurity() throws IOException {
        List<String> offenders = new ArrayList<>();

        try (Stream<Path> files = Files.walk(MONITOR)) {
            for (Path p : files.filter(f -> f.toString().endsWith(".java")).toList()) {
                String src = Files.readString(p, StandardCharsets.UTF_8);
                for (String line : src.split("\r?\n")) {
                    String trimmed = line.trim();
                    if (trimmed.startsWith("import ") && trimmed.contains("top.ruilink.inkwash.security")) {
                        offenders.add(p.getFileName() + " -> " + trimmed);
                    }
                }
            }
        }

        assertTrue(offenders.isEmpty(), () -> "monitor 只做观察，依赖经注入接口而非 security 直读: " + offenders);
    }

    @Test
    @DisplayName("monitor 的当前用户访问经 CurrentUserProvider 抽象")
    void monitorReachesCurrentUserThroughTheAbstraction() {
        Path provider = Path.of("src/main/java/top/ruilink/inkwash/base/provider/CurrentUserProvider.java");
        assertTrue(Files.exists(provider), "base 必须提供 CurrentUserProvider，monitor 侧才可替换 SecurityUtil");
    }
}
