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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import picocli.CommandLine;

/**
 * `generate` without any private key used to sign a throwaway-key license and
 * exit 0: a forgetful maintainer (or CI script) shipped an unvalidatable
 * license marked as a success (cmd review #1). It must fail loudly instead; the
 * keygen command keeps its "no key yet, mint one" behaviour.
 *
 * @author Dyllon
 * @since 0.5.1
 */
@DisplayName("generate 私钥缺失必须报错退出 1（review cmd#1）")
class GenerateCommandTest {

    private record RunResult(int exitCode, String stderr, String stdout) {
    }

    /** Runs a full in-process generate invocation with both streams captured. */
    private static RunResult runGenerate(String... args) {
        PrintStream originalErr = System.err;
        PrintStream originalOut = System.out;
        var errSink = new ByteArrayOutputStream();
        var outSink = new ByteArrayOutputStream();
        System.setErr(new PrintStream(errSink, true, StandardCharsets.UTF_8));
        System.setOut(new PrintStream(outSink, true, StandardCharsets.UTF_8));
        try {
            int exit = new CommandLine(new GenerateCommand()).execute(args);
            return new RunResult(exit, errSink.toString(StandardCharsets.UTF_8),
                outSink.toString(StandardCharsets.UTF_8));
        } finally {
            System.setErr(originalErr);
            System.setOut(originalOut);
        }
    }

    private static int exitOf(String... args) {
        return new CommandLine(new LicenseCommand()).execute(args);
    }

    @Test
    @DisplayName("无私钥时生成 TRIAL license 也必须退出 1，不再签出废 license")
    void generate_WithoutPrivateKey_FailsLoudly() {
        // resolvePrivateKey reads the real environment; this test needs it unset.
        assumeTrue(System.getenv("INKWASH_PRIVATE_KEY") == null, "test requires no INKWASH_PRIVATE_KEY env");

        RunResult result = runGenerate("-o", "Acme", "-e", "a@example.com", "-t", "TRIAL", "--edition", "trial",
            "--users", "5", "--days", "30");

        assertEquals(1, result.exitCode(), "no private key must abort with exit 1");
        assertTrue(result.stderr().contains("private key"), "stderr must explain the missing private key");
        assertFalse(result.stdout().contains("License Generated Successfully"), "must not print the success banner");
    }

    @Test
    @DisplayName("keygen 后携带私钥文件的普通生成路径不受影响（回归）")
    void generate_WithPrivateKeyFile_StillWorks(@TempDir Path dir) {
        Path priv = dir.resolve("private.pem");
        Path pub = dir.resolve("public.pem");
        assertEquals(0, exitOf("keygen", "--private-key-file", priv.toString(), "--public-key-file", pub.toString()));

        Path lic = dir.resolve("trial.dat");
        RunResult result = runGenerate("-o", "Acme", "-e", "a@example.com", "-t", "TRIAL", "--edition", "trial",
            "--users", "5", "--days", "30", "--private-key-file", priv.toString(), "--output", lic.toString());

        assertEquals(0, result.exitCode(), "with a real private key generate must succeed");
        assertTrue(result.stdout().contains("License Generated Successfully"), "success banner printed");
        assertTrue(java.nio.file.Files.exists(lic), "license file written");
    }

    /**
     * review cmd L-07: the module list must actually follow the edition and an
     * explicit --modules list must be written into the license — the old hard-coded
     * list made --edition meaningless for module gating.
     */
    @Test
    @DisplayName("L-07 modules 默认随 edition 全量，显式 --modules 覆盖")
    void generate_defaultsModulesFromEdition_andAcceptsExplicitList(@TempDir Path dir) throws Exception {
        Path priv = dir.resolve("private.pem");
        Path pub = dir.resolve("public.pem");
        assertEquals(0, exitOf("keygen", "--private-key-file", priv.toString(), "--public-key-file", pub.toString()));

        RunResult trial = runGenerate("-o", "Acme", "-e", "a@example.com", "-t", "TRIAL", "--edition", "trial",
            "--days", "10", "--private-key-file", priv.toString(), "--public-key-file", pub.toString(), "--output",
            dir.resolve("t1.dat").toString());
        assertEquals(0, trial.exitCode());
        assertTrue(trial.stdout().contains("Modules: system, monitor, cms"),
            "edition default must stamp every module (system, monitor, cms), got: "
                + extractModulesLine(trial.stdout()));

        RunResult custom = runGenerate("-o", "Acme", "-e", "a@example.com", "-t", "TRIAL", "--edition", "trial",
            "--days", "10", "--modules", "system", "--private-key-file", priv.toString(), "--public-key-file",
            pub.toString(), "--output", dir.resolve("t2.dat").toString());
        assertEquals(0, custom.exitCode(), "an explicit --modules list must be accepted");
        assertEquals("Modules: system", extractModulesLine(custom.stdout()),
            "explicit --modules system must replace the edition default");
    }

    private static String extractModulesLine(String stdout) {
        for (String line : stdout.split("\n")) {
            if (line.startsWith("Modules: ")) {
                return line.strip();
            }
        }
        return "";
    }

    /**
     * review cmd L-08: the generate parameter matrix is validated up front, so
     * nonsensical combinations are rejected loudly instead of minting licenses that
     * contradict their own edition.
     */
    @Nested
    @DisplayName("L-08 生成参数组合校验矩阵")
    class ValidationMatrix {

        @Test
        @DisplayName("TRIAL 类型必须搭配 trial edition：TRIAL+enterprise 拒绝")
        void trialWithEnterpriseEditionRejected(@TempDir Path dir) throws Exception {
            Path priv = dir.resolve("private.pem");
            Path pub = dir.resolve("public.pem");
            assertEquals(0,
                exitOf("keygen", "--private-key-file", priv.toString(), "--public-key-file", pub.toString()));

            int exit = exitOf("generate", "-o", "Acme", "-e", "a@example.com", "-t", "TRIAL", "--edition", "enterprise",
                "--private-key-file", priv.toString());
            assertNotEquals(0, exit, "TRIAL requires edition=trial");
        }

        @Test
        @DisplayName("PERMANENT 不接受 --days>0：PERMANENT+--days 30 拒绝")
        void permanentWithDaysRejected(@TempDir Path dir) throws Exception {
            Path priv = dir.resolve("private.pem");
            Path pub = dir.resolve("public.pem");
            assertEquals(0,
                exitOf("keygen", "--private-key-file", priv.toString(), "--public-key-file", pub.toString()));

            int exit = exitOf("generate", "-o", "Acme", "-e", "a@example.com", "--edition", "enterprise", "-m",
                "a1b2c3d4e5f6a7b8c9d0e1f2a3b4c5d6", "--days", "30", "--private-key-file", priv.toString());
            assertNotEquals(0, exit, "PERMANENT does not accept --days");
        }

        @Test
        @DisplayName("TRIAL 用户数超过 TRIAL 上限（10000 > 10）拒绝")
        void trialOverUserCapRejected(@TempDir Path dir) throws Exception {
            Path priv = dir.resolve("private.pem");
            Path pub = dir.resolve("public.pem");
            assertEquals(0,
                exitOf("keygen", "--private-key-file", priv.toString(), "--public-key-file", pub.toString()));

            int exit = exitOf("generate", "-o", "Acme", "-e", "a@example.com", "-t", "TRIAL", "--users", "10000",
                "--private-key-file", priv.toString());
            assertNotEquals(0, exit, "TRIAL effective maxUsers must respect TRIAL_MAX_USERS");
        }

        @Test
        @DisplayName("TRIAL 显式 --days 0 拒绝（试用必须给正数天数或省略）")
        void trialWithExplicitZeroDaysRejected(@TempDir Path dir) throws Exception {
            Path priv = dir.resolve("private.pem");
            Path pub = dir.resolve("public.pem");
            assertEquals(0,
                exitOf("keygen", "--private-key-file", priv.toString(), "--public-key-file", pub.toString()));

            int exit = exitOf("generate", "-o", "Acme", "-e", "a@example.com", "-t", "TRIAL", "--days", "0",
                "--private-key-file", priv.toString());
            assertNotEquals(0, exit, "explicit --days 0 is meaningless for TRIAL");
        }

        @Test
        @DisplayName("--users 与 edition 默认不等：允许生成但 stderr 提示警告")
        void maxUsersDeviationWarns(@TempDir Path dir) throws Exception {
            Path priv = dir.resolve("private.pem");
            Path pub = dir.resolve("public.pem");
            assertEquals(0,
                exitOf("keygen", "--private-key-file", priv.toString(), "--public-key-file", pub.toString()));

            RunResult result = runGenerate("-o", "Acme", "-e", "a@example.com", "--edition", "personal", "--users",
                "10000", "--machine", "a1b2c3d4e5f6a7b8c9d0e1f2a3b4c5d6", "--private-key-file", priv.toString(),
                "--output", dir.resolve("w.dat").toString());

            assertEquals(0, result.exitCode(), "deviating maxUsers is allowed, just warned");
            assertTrue(result.stderr().contains("warning: maxUsers"),
                "stderr must warn that maxUsers differs from the edition default, got: " + result.stderr());
        }
    }

    @Test
    @DisplayName("大写/带空格的 32 位 hex 机器码被 trim+小写归一化后接受")
    void generate_HexMachineCodeVariant_IsNormalized_AndAccepted(@TempDir Path dir) {
        Path priv = newKeyPair(dir);

        RunResult result = runGenerate("-o", "Acme", "-e", "a@example.com", "--days", "0", "--machine",
            "  A1B2C3D4E5F6A7B8C9D0E1F2A3B4C5D6  ", "--private-key-file", priv.toString());

        assertEquals(0, result.exitCode(), "hex machine code with case/space slop must normalize and sign");
        assertTrue(result.stdout().contains("Machine Code: a1b2c3d4e5f6a7b8c9d0e1f2a3b4c5d6"),
            "must sign the normalized lowercase code, got: " + result.stdout());
    }

    @Test
    @DisplayName("冒号分隔的 MAC 不是机器码，必须退出 1")
    void generate_ColonSeparatedMac_IsRejected(@TempDir Path dir) {
        Path priv = newKeyPair(dir);

        RunResult result = runGenerate("-o", "Acme", "-e", "a@example.com", "--days", "0", "--machine",
            "aa:bb:cc:dd:ee:ff", "--private-key-file", priv.toString());

        assertEquals(1, result.exitCode(), "a colon-separated MAC must not be signed as a machine code");
        assertTrue(result.stderr().contains("machine code"), "stderr must explain the format problem");
    }

    @Test
    @DisplayName("非 32 位 hex 的机器码必须退出 1")
    void generate_NonHexMachineCode_IsRejected(@TempDir Path dir) {
        Path priv = newKeyPair(dir);

        RunResult result = runGenerate("-o", "Acme", "-e", "a@example.com", "--days", "0", "--machine",
            "not-a-real-machine-code", "--private-key-file", priv.toString());

        assertEquals(1, result.exitCode());
    }

    @Test
    @DisplayName("--users 负数必须退出 1，0 的版本默认语义保留")
    void generate_NegativeUsers_IsRejected(@TempDir Path dir) {
        Path priv = newKeyPair(dir);

        RunResult result = runGenerate("-o", "Acme", "-e", "a@example.com", "-t", "TRIAL", "--edition", "trial",
            "--users", "-50", "--private-key-file", priv.toString());

        assertEquals(1, result.exitCode(), "a negative user cap must not be signed");
    }

    @Test
    @DisplayName("--days 负数必须退出 1，0 的永久语义保留")
    void generate_NegativeDays_IsRejected(@TempDir Path dir) {
        Path priv = newKeyPair(dir);

        RunResult result = runGenerate("-o", "Acme", "-e", "a@example.com", "--days", "-30", "--machine",
            "a1b2c3d4e5f6a7b8c9d0e1f2a3b4c5d6", "--private-key-file", priv.toString());

        assertEquals(1, result.exitCode(), "a negative validity window must not be signed");
    }

    /**
     * review cmd L-12: a mismatched pair used to print "Generated Successfully" and
     * exit 0 while nobody could ever validate the output.
     */
    @Test
    @DisplayName("私钥与公钥不配对时退出 1，且不打印成功横幅（L-12）")
    void generate_MismatchedKeyPair_FailsLoudly(@TempDir Path dir) {
        Path privA = dir.resolve("a-private.pem");
        Path pubA = dir.resolve("a-public.pem");
        Path privB = dir.resolve("b-private.pem");
        Path pubB = dir.resolve("b-public.pem");
        assertEquals(0, exitOf("keygen", "--private-key-file", privA.toString(), "--public-key-file", pubA.toString()));
        assertEquals(0, exitOf("keygen", "--private-key-file", privB.toString(), "--public-key-file", pubB.toString()));

        RunResult result = runGenerate("-o", "Acme", "-e", "a@example.com", "-t", "TRIAL", "--edition", "trial",
            "--days", "10", "--private-key-file", privA.toString(), "--public-key-file", pubB.toString());

        assertEquals(1, result.exitCode(), "a mismatched pair cannot produce a valid license");
        assertTrue(result.stderr().contains("mismatch"), "stderr must name the mismatch, got: " + result.stderr());
        assertFalse(result.stdout().contains("License Generated Successfully"), "must not claim success");
    }

    /**
     * review cmd L-13: --output used to overwrite by default, silently replacing a
     * previously delivered licence.
     */
    @Test
    @DisplayName("--output 已存在时拒绝覆盖，--force 才允许（L-13）")
    void generate_OutputRefusesOverwriteWithoutForce(@TempDir Path dir) throws Exception {
        Path priv = newKeyPair(dir);
        Path lic = dir.resolve("license.dat");
        assertEquals(0, runGenerate("-o", "Acme", "-e", "a@example.com", "-t", "TRIAL", "--edition", "trial", "--days",
            "10", "--private-key-file", priv.toString(), "--output", lic.toString()).exitCode());
        String first = java.nio.file.Files.readString(lic);

        RunResult refused = runGenerate("-o", "Acme", "-e", "a@example.com", "-t", "TRIAL", "--edition", "trial",
            "--days", "10", "--private-key-file", priv.toString(), "--output", lic.toString());
        assertEquals(1, refused.exitCode(), "existing --output must be refused without --force");
        assertTrue(refused.stderr().contains("already exists"), "stderr must explain the collision");
        assertEquals(first, java.nio.file.Files.readString(lic), "the existing artefact must be untouched");

        RunResult forced = runGenerate("-o", "Acme", "-e", "a@example.com", "-t", "TRIAL", "--edition", "trial",
            "--days", "10", "--private-key-file", priv.toString(), "--output", lic.toString(), "--force");
        assertEquals(0, forced.exitCode(), "--force must allow an explicit overwrite");
    }

    /**
     * review cmd L-15: the actionable PKCS#1 conversion hint lives in the cause
     * chain and used to be swallowed behind "License key initialization failed".
     */
    @Test
    @DisplayName("PKCS#1 私钥失败时把 openssl 转换指引打印给用户（L-15）")
    void generate_Pkcs1Key_PrintsConversionGuidance(@TempDir Path dir) throws Exception {
        Path badKey = dir.resolve("pkcs1.pem");
        String body = java.util.Base64.getEncoder().encodeToString("not-a-real-key".getBytes(StandardCharsets.UTF_8));
        java.nio.file.Files.writeString(badKey,
            "-----BEGIN RSA PRIVATE KEY-----\n" + body + "\n-----END RSA PRIVATE KEY-----\n");

        RunResult result = runGenerate("-o", "Acme", "-e", "a@example.com", "-t", "TRIAL", "--edition", "trial",
            "--days", "10", "--private-key-file", badKey.toString());

        assertEquals(1, result.exitCode());
        String reported = result.stderr().lines().filter(line -> line.startsWith("Error generating license:"))
            .findFirst().orElse("");
        assertTrue(reported.contains("openssl pkcs8"),
            "the user-facing error must carry the conversion hint, got: " + reported);
    }

    /**
     * review cmd L-20: signing used to have no machine-readable record, so an audit
     * pipeline had to scrape the human banner.
     */
    @Test
    @DisplayName("--json 输出单个可解析对象，不含横幅（L-20）")
    void generate_JsonOutputIsMachineReadable(@TempDir Path dir) throws Exception {
        Path priv = newKeyPair(dir);

        RunResult result = runGenerate("-o", "Acme", "-e", "a@example.com", "-t", "TRIAL", "--edition", "trial",
            "--days", "10", "--private-key-file", priv.toString(), "--json");

        assertEquals(0, result.exitCode());
        var json = tools.jackson.databind.json.JsonMapper.builder().build().readTree(result.stdout().trim());
        assertEquals("Acme", json.get("holder").asString());
        assertEquals("TRIAL", json.get("type").asString());
        assertEquals("trial", json.get("edition").asString());
        assertEquals("system", json.get("modules").get(0).asString(), "modules must be a JSON array");
        assertTrue(json.get("license").asString().length() > 20, "the signed envelope must be in the record");
        assertTrue(json.get("keyId").asString().matches("[0-9a-f]{64}"), "kid must identify the signing key");
        assertFalse(result.stdout().contains("License Generated Successfully"), "JSON mode must suppress the banner");
    }

    /** Creates a fresh key pair in dir, returns the private key path. */
    private static Path newKeyPair(Path dir) {
        Path priv = dir.resolve("private.pem");
        Path pub = dir.resolve("public.pem");
        assertEquals(0, new CommandLine(new LicenseCommand()).execute("keygen", "--private-key-file", priv.toString(),
            "--public-key-file", pub.toString()));
        return priv;
    }
}
