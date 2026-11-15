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
package top.ruilink.inkwash.cmd;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import picocli.CommandLine;

/**
 * The machine code output must disclose which hardware factors produced the
 * code (cmd review #9) and `generate --machine-auto` must carry the same
 * diagnostics; without them a user cannot tell whether the code will survive a
 * NIC swap or a container restart (cmd #3/#4).
 *
 * @author Dyllon
 * @since 0.5.1
 */
@DisplayName("机器码输出带 source 诊断（review cmd#3/#4/#9）")
class MachineCodeCommandTest {

    private record RunResult(int exitCode, String stderr, String stdout) {
    }

    private static RunResult run(Object command, String... args) {
        PrintStream originalErr = System.err;
        PrintStream originalOut = System.out;
        var errSink = new ByteArrayOutputStream();
        var outSink = new ByteArrayOutputStream();
        System.setErr(new PrintStream(errSink, true, StandardCharsets.UTF_8));
        System.setOut(new PrintStream(outSink, true, StandardCharsets.UTF_8));
        try {
            int exit = new CommandLine(command).execute(args);
            return new RunResult(exit, errSink.toString(StandardCharsets.UTF_8),
                outSink.toString(StandardCharsets.UTF_8));
        } finally {
            System.setErr(originalErr);
            System.setOut(originalOut);
        }
    }

    @Test
    @DisplayName("machine-code 输出包含 Source 诊断行（macs=os=hostname=）")
    void machineCode_PrintsSourceLine() {
        RunResult result = run(new MachineCodeCommand());

        assertEquals(0, result.exitCode());
        assertTrue(result.stdout().matches("(?s).*Source: macs=\\d+,os=.+hostname=.+\\s*"),
            "must disclose the fingerprint source factors, got: " + result.stdout());
        assertTrue(result.stdout().matches("(?s).*Machine Code: [0-9a-f]{32}\\b.*"),
            "machine code line format regressed");
    }

    @Test
    @DisplayName("generate --machine-auto 同样打印 source 诊断并成功签名")
    void generate_MachineAuto_PrintsSource(@TempDir Path dir) {
        Path priv = dir.resolve("private.pem");
        Path pub = dir.resolve("public.pem");
        assertEquals(0, new CommandLine(new LicenseCommand()).execute("keygen", "--private-key-file", priv.toString(),
            "--public-key-file", pub.toString()));

        RunResult result = run(new GenerateCommand(), "-o", "Acme", "-e", "a@example.com", "--days", "0",
            "--machine-auto", "--private-key-file", priv.toString());

        assertEquals(0, result.exitCode(), "--machine-auto must still produce a license");
        assertTrue(result.stdout().contains("Fingerprint source: macs="),
            "auto binding must disclose the fingerprint source, got: " + result.stdout());
    }
}
