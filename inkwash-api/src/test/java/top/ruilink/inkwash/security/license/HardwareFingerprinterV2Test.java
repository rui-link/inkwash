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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Pins the v2 fingerprint semantics on the verifier side.
 *
 * @author Dyllon
 * @since 0.5.1
 */
class HardwareFingerprinterV2Test {

    @Test
    @DisplayName("v2：canonical 以 v2| 开头且不含 os.version 参与项")
    void canonicalIsV2AndOmitsOsVersion() {
        String canonical = HardwareFingerprinter.fingerprint().fingerprint();
        String osVersion = System.getProperty("os.version");

        assertTrue(canonical.startsWith("v2|"), "canonical must carry the v2 marker, got: " + canonical);
        assertFalse(canonical.contains(osVersion),
            "L-03: os.version must not participate in the fingerprint input (OS upgrades revoke licenses), got: "
                + canonical);
    }

    @Test
    @DisplayName("机器码仍是 32 位小写十六进制且 JVM 内稳定")
    void machineCodeStays32HexAndDeterministic() {
        String a = HardwareFingerprinter.machineCode();
        assertEquals(32, a.length());
        assertTrue(a.matches("[0-9a-f]{32}"));
        assertEquals(a, HardwareFingerprinter.machineCode(), "machine code must be stable within the same JVM");
    }
}
