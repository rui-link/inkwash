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
package top.ruilink.inkwash.base.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
import org.junit.jupiter.api.io.TempDir;

/**
 * Source-text guard against service implementations growing back into
 * god-classes. Every {@code service/impl/*.java} file must stay within
 * {@value #MAX_LINES} lines; a file that legitimately needs more must carry the
 * {@value #MARKER} marker so the debt is explicit and reviewable.
 *
 * <p>
 * The cap is a backstop, not a target: the current largest implementation is
 * well under it, and the intended remedy for a breach is to extract a
 * collaborator (as {@code PasswordResetService} was extracted from
 * {@code UserServiceImpl}) rather than to add the marker.
 * </p>
 *
 * @author Dyllon
 * @since 0.5.1
 */
class ServiceSizeGuardTest {

    private static final Path SRC = Path.of("src/main/java/top/ruilink/inkwash");

    /** Maximum physical line count for one service implementation. */
    private static final int MAX_LINES = 560;

    /** Marks an intentionally oversized implementation. */
    private static final String MARKER = "service-size:grandfathered";

    @Test
    @DisplayName("service/impl 下的实现类不超过 560 行，超限必须显式登记")
    void serviceImplementationsStayWithinBudget() throws IOException {
        List<String> offenders = findOffenders(SRC);

        assertTrue(offenders.isEmpty(), () -> "以下服务实现类超过 " + MAX_LINES + " 行，请拆分或在文件头注明 " + MARKER + "：\n"
            + String.join("\n", offenders));
    }

    @Test
    @DisplayName("守卫本身能识别超限文件，也尊重显式登记标记")
    void guardDetectsOversizedFiles(@TempDir Path tempDir) throws IOException {
        Path serviceImpl = Files.createDirectories(tempDir.resolve("service").resolve("impl"));
        Files.writeString(serviceImpl.resolve("SmallServiceImpl.java"), "class SmallServiceImpl {}\n");
        Path oversized = serviceImpl.resolve("BigServiceImpl.java");
        Files.writeString(oversized, oversizedSource(false));

        List<String> offenders = findOffenders(tempDir);
        assertEquals(1, offenders.size(), "超过 560 行的文件必须被发现");
        assertTrue(offenders.get(0).contains("BigServiceImpl.java"));

        Files.writeString(oversized, oversizedSource(true));
        assertTrue(findOffenders(tempDir).isEmpty(), "带有显式登记标记的文件应被放行");
    }

    private static String oversizedSource(boolean grandfathered) {
        StringBuilder source = new StringBuilder();
        if (grandfathered) {
            source.append("// ").append(MARKER).append('\n');
        }
        for (int i = 0; i < MAX_LINES + 1; i++) {
            source.append("// line ").append(i).append('\n');
        }
        return source.toString();
    }

    private static List<String> findOffenders(Path root) throws IOException {
        List<String> offenders = new ArrayList<>();
        try (Stream<Path> files = Files.walk(root)) {
            for (Path file : files.filter(ServiceSizeGuardTest::isServiceImplementation).toList()) {
                List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
                if (lines.size() <= MAX_LINES) {
                    continue;
                }
                if (lines.stream().anyMatch(line -> line.contains(MARKER))) {
                    continue;
                }
                offenders.add(root.relativize(file).toString().replace('\\', '/') + " (" + lines.size() + " 行)");
            }
        }
        return offenders;
    }

    private static boolean isServiceImplementation(Path file) {
        String path = file.toString().replace('\\', '/');
        return path.contains("/service/impl/") && path.endsWith(".java");
    }
}
