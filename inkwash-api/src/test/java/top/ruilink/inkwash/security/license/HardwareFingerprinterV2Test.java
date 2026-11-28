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

import java.net.InetAddress;
import java.util.List;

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
    @DisplayName("canonical 与 source 不再包含 VERSION_MARKER 或 os.version")
    void canonicalAndSourceUseOnlyStableInputs() throws Exception {
        List<String> macs = HardwareFingerprinter.collectMacAddresses();
        String osName = trimProperty("os.name");
        String osArch = trimProperty("os.arch");
        String hostname = hostnameOrEmpty();
        String expectedCanonical = String.join("|", macs.isEmpty() ? "" : String.join(",", macs), osName, osArch,
            hostname);
        String expectedSource = "macs=" + macs.size() + ",os=" + osName + " " + osArch + ",hostname="
            + (hostname.isEmpty() ? "-" : hostname);
        FingerprintResult sample = HardwareFingerprinter.fingerprint();

        assertEquals(expectedCanonical, sample.fingerprint());
        assertEquals(expectedSource, sample.source());
        assertFalse(sample.fingerprint().startsWith("v2|"));
    }

    private static String trimProperty(String key) {
        String value = System.getProperty(key);
        return value == null ? "" : value.trim();
    }

    private static String hostnameOrEmpty() throws Exception {
        try {
            return String.valueOf(InetAddress.getLocalHost().getHostName());
        } catch (Exception e) {
            return "";
        }
    }

    @Test
    @DisplayName("机器码仍是 32 位小写十六进制且 JVM 内稳定")
    void machineCodeStays32HexAndDeterministic() {
        String a = HardwareFingerprinter.machineCode();
        assertEquals(32, a.length());
        assertTrue(a.matches("[0-9a-f]{32}"));
        assertEquals(a, HardwareFingerprinter.machineCode(), "machine code must be stable within the same JVM");
    }

    @Test
    @DisplayName("采样结果暴露 hasMac，与本次物理网卡采集结果一致（与 CLI 对齐）")
    void sampledFingerprintExposesHasMac() {
        FingerprintResult sample = HardwareFingerprinter.fingerprint();

        assertEquals(!HardwareFingerprinter.collectMacAddresses().isEmpty(), sample.hasMac(),
            "hasMac must report whether a physical NIC contributed to this sample");
    }

    @Test
    @DisplayName("一次采样即可派生机器码，与重新枚举的结果一致（L-17，与 CLI 对齐）")
    void sampledMachineCodeMatchesStandaloneCall() {
        FingerprintResult sample = HardwareFingerprinter.fingerprint();

        assertEquals(HardwareFingerprinter.machineCode(), sample.machineCode());
        assertEquals(HardwareFingerprinter.machineCode(sample.fingerprint()), sample.machineCode());
    }
}
