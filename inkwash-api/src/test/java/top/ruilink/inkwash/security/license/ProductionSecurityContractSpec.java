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
package top.ruilink.inkwash.security.license;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;

class ProductionSecurityContractSpec {

    @Test
    void docsMatchBundledKeyAndActuatorExposure() throws Exception {
        String base = Files.readString(Path.of("src/main/resources/application.yaml"));
        String prod = Files.readString(Path.of("src/main/resources/application-prod.yaml"));
        String docs = Files.readString(Path.of("../reference/system-design.md"));

        assertTrue(base.contains("public-key: ${LICENSE_PUBLIC_KEY:"));
        assertFalse(prod.lines()
            .filter(line -> !line.stripLeading().startsWith("#"))
            .anyMatch(line -> line.contains("public-key: ${LICENSE_PUBLIC_KEY:}")));
        assertTrue(base.contains("include: health,info,metrics,prometheus"));
        assertTrue(prod.contains("include: health,info,metrics,prometheus"));
        assertTrue(docs.contains("health,info,metrics,prometheus"));
        assertTrue(docs.contains("License 公钥随制品内置"));
        assertFalse(docs.contains("prod 无内置默认公钥"));
        assertFalse(docs.contains("prod 无内置默认，必须 `LICENSE_PUBLIC_KEY`"));
        assertFalse(docs.contains("仅暴露 health/info"));
        assertFalse(docs.contains("| 可观测 | health/info"));
    }
}
