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
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import picocli.CommandLine;

import top.ruilink.inkwash.cmd.license.HardwareFingerprinter;
import top.ruilink.inkwash.cmd.license.LicenseData;
import top.ruilink.inkwash.cmd.license.LicenseGenerator;
import top.ruilink.inkwash.cmd.license.LicenseKeyManager;

/**
 * Validating a machine-bound license without passing --machine used to exit 1
 * with "License requires machine code binding", so the README self-check on the
 * target machine looked broken (cmd review #5). The CLI can compute the local
 * machine code itself; it must auto-bind unless an explicit --machine wins.
 *
 * @author Dyllon
 * @since 0.5.1
 */
@DisplayName("validate 自检自动取本机机器码（review cmd#5）")
class ValidateCommandTest {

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

    /** keygen → generate --machine <local code> → validate, per @TempDir. */
    private record Fixture(Path license, Path publicKey) {
    }

    private static Fixture machineBoundLicense(Path dir) {
        Path priv = dir.resolve("private.pem");
        Path pub = dir.resolve("public.pem");
        assertEquals(0, new CommandLine(new LicenseCommand()).execute("keygen", "--private-key-file", priv.toString(),
            "--public-key-file", pub.toString()));
        String localCode = HardwareFingerprinter.machineCode();
        Path lic = dir.resolve("license.dat");
        assertEquals(0, new CommandLine(new GenerateCommand()).execute("-o", "Acme", "-e", "a@example.com", "--days",
            "0", "--machine", localCode, "--private-key-file", priv.toString(), "--output", lic.toString()));
        return new Fixture(lic, pub);
    }

    @Test
    @DisplayName("绑定 license 不传 --machine 时自动用本机码并成功")
    void validate_MachineBoundLicense_AutoUsesLocalMachineCode(@TempDir Path dir) {
        Fixture fixture = machineBoundLicense(dir);

        RunResult result = run(new ValidateCommand(), "--license", fixture.license().toString(), "--public-key-file",
            fixture.publicKey().toString());

        assertEquals(0, result.exitCode(), "self-check without --machine must auto-bind the local code");
    }

    @Test
    @DisplayName("显式传 --machine 仍然优先且错码仍拒绝")
    void validate_WrongExplicitMachine_StillRejected(@TempDir Path dir) {
        Fixture fixture = machineBoundLicense(dir);

        RunResult result = run(new ValidateCommand(), "--license", fixture.license().toString(), "--public-key-file",
            fixture.publicKey().toString(), "--machine", "ffffffffffffffffffffffffffffffff");

        assertNotEquals(0, result.exitCode(), "an explicit wrong machine code must still fail");
    }

    /**
     * review cmd L-09: the delivered party verifies with *a* public key, which does
     * not prove the license came from the official signer. validate must print the
     * trusted key's fingerprint (SHA-256 of the X.509 encoding) and support pinning
     * it with --expect-key-fingerprint, so a wrong-key delivery fails closed
     * instead of "validating fine".
     */
    @Test
    @DisplayName("validate 输出公钥指纹（X.509 编码的 SHA-256，64 位小写 hex）")
    void validate_PrintsPublicKeyFingerprint(@TempDir Path dir) throws Exception {
        Fixture fixture = machineBoundLicense(dir);

        RunResult result = run(new ValidateCommand(), "--license", fixture.license().toString(), "--public-key-file",
            fixture.publicKey().toString());

        assertEquals(0, result.exitCode());
        assertTrue(
            result.stdout().contains("Public key fingerprint (sha256): " + expectedFingerprint(fixture.publicKey())),
            "stdout must carry the trusted key fingerprint, got: " + result.stdout());
    }

    @Test
    @DisplayName("--expect-key-fingerprint 正确值放行，错误值 exit 非 0 并明示不匹配")
    void validate_ExpectFingerprint_PinsTrustedRoot(@TempDir Path dir) throws Exception {
        Fixture fixture = machineBoundLicense(dir);
        String fingerprint = expectedFingerprint(fixture.publicKey());

        RunResult ok = run(new ValidateCommand(), "--license", fixture.license().toString(), "--public-key-file",
            fixture.publicKey().toString(), "--expect-key-fingerprint", fingerprint);
        assertEquals(0, ok.exitCode(), "matching pinned fingerprint must pass");

        RunResult bad = run(new ValidateCommand(), "--license", fixture.license().toString(), "--public-key-file",
            fixture.publicKey().toString(), "--expect-key-fingerprint", "0".repeat(64));
        assertNotEquals(0, bad.exitCode(), "a mismatching pinned fingerprint must fail closed");
        assertTrue(bad.stderr().contains("fingerprint"),
            "stderr must name the mismatching fingerprint, got: " + bad.stderr());
    }

    /**
     * review cmd L-10: case/space slop in --machine must not cause a false
     * mismatch.
     */
    @Test
    @DisplayName("--machine 大写/空白会被归一化后匹配（L-10）")
    void validate_UppercaseMachineCode_IsNormalized(@TempDir Path dir) {
        Fixture fixture = machineBoundLicense(dir);
        String localCode = HardwareFingerprinter.machineCode();

        RunResult result = run(new ValidateCommand(), "--license", fixture.license().toString(), "--public-key-file",
            fixture.publicKey().toString(), "--machine", "  " + localCode.toUpperCase(Locale.ROOT) + "  ");

        assertEquals(0, result.exitCode(), "uppercase/padded machine code must normalize and match");
    }

    /**
     * Expiration date is now enforced (CODE-REVIEW #7): validate prints the real
     * expiry and rejects a license whose expirationDate has passed.
     */
    @Test
    @DisplayName("validate 输出到期日期，过期授权被拒绝")
    void validate_ExpiryIsEnforced(@TempDir Path dir) throws Exception {
        Path priv = dir.resolve("private.pem");
        Path pub = dir.resolve("public.pem");
        assertEquals(0, new CommandLine(new LicenseCommand()).execute("keygen", "--private-key-file", priv.toString(),
            "--public-key-file", pub.toString()));
        Path lic = dir.resolve("trial.dat");
        assertEquals(0,
            new CommandLine(new GenerateCommand()).execute("-o", "Acme", "-e", "a@example.com", "-t", "TRIAL",
                "--edition", "trial", "--days", "10", "--private-key-file", priv.toString(), "--output",
                lic.toString()));

        RunResult result = run(new ValidateCommand(), "--license", lic.toString(), "--public-key-file", pub.toString());

        assertEquals(0, result.exitCode());
        assertTrue(result.stdout().contains("Expires At: "), "stdout must print expirationDate: " + result.stdout());
        assertTrue(!result.stdout().contains("(recorded only; not enforced)"),
            "expirationDate is enforced, no recorded-only note expected");

        var keys = new LicenseKeyManager(Files.readString(priv).trim(), null);
        var expired = LicenseData.builder().subject("Inkwash").holder("Acme")
            .email("a@example.com").issuedDate(LocalDateTime.now().minusDays(2))
            .expirationDate(LocalDateTime.now().minusDays(1))
            .type(LicenseData.LicenseType.TRIAL).maxUsers(10).edition("trial")
            .modules(List.of("system")).version(1).build();
        Path expiredLic = dir.resolve("expired.dat");
        Files.writeString(expiredLic,
            new LicenseGenerator(keys).generateLicense(expired));

        RunResult expiredResult = run(new ValidateCommand(), "--license", expiredLic.toString(), "--public-key-file",
            pub.toString());

        assertNotEquals(0, expiredResult.exitCode());
        assertTrue(expiredResult.stderr().contains("License expired at"),
            "stderr must report EXPIRED reason, got: " + expiredResult.stderr());
    }

    /** The fingerprint validate must print, computed from the public key PEM. */
    private static String expectedFingerprint(Path publicKeyPem) throws Exception {
        var keyManager = new LicenseKeyManager(null,
            Files.readString(publicKeyPem).trim());
        byte[] encoded = keyManager.getPublicKey().getEncoded();
        byte[] hash = MessageDigest.getInstance("SHA-256").digest(encoded);
        StringBuilder sb = new StringBuilder(64);
        for (byte b : hash) {
            sb.append(String.format("%02x", b));
        }
        return sb.toString();
    }
}
