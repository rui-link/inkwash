package top.ruilink.inkwash.cmd;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import picocli.CommandLine;

/**
 * Licence keygen, generate and validate subcommand exit code unit tests.
 *
 * @author Dyllon
 * @since 0.5.1
 */
class LicenseCommandTest {

    private int execute(String... args) {
        return new CommandLine(new LicenseCommand()).execute(args);
    }

    @Test
    void rootWithNoArgsPrintsUsageAndExitsNonZero() {
        assertNotEquals(0, execute());
    }

    /**
     * Root `--version` used to hard-code "1.0.0" while the pom says 0.5.1 (cmd
     * review #10): support reports carried a version that did not exist.
     */
    @Test
    void rootVersionDoesNotPrintHardcoded100() {
        var outSink = new ByteArrayOutputStream();
        PrintStream originalOut = System.out;
        System.setOut(new PrintStream(outSink, true, StandardCharsets.UTF_8));
        try {
            new CommandLine(new LicenseCommand()).execute("--version");
        } finally {
            System.setOut(originalOut);
        }
        String out = outSink.toString(StandardCharsets.UTF_8);
        assertNotEquals("", out.trim(), "--version must print something");
        assertFalse(out.contains("1.0"), "must not print the stale hard-coded 1.0.0, got: " + out);
    }

    /**
     * The manifest attribute must exist, otherwise the runtime lookup is dead code.
     */
    @Test
    void pomKeepsImplementationVersionManifestEntry() throws Exception {
        String pom = java.nio.file.Files.readString(java.nio.file.Path.of("pom.xml"), StandardCharsets.UTF_8);
        assertTrue(pom.contains("<Implementation-Version>${project.version}</Implementation-Version>"),
            "maven-jar-plugin archive manifestEntries must embed Implementation-Version");
    }

    @Test
    void keygenRefusesToOverwriteExistingKeyWithoutForce(@TempDir Path dir) {
        Path priv = dir.resolve("private.pem");
        Path pub = dir.resolve("public.pem");
        assertEquals(0, execute("keygen", "--private-key-file", priv.toString(), "--public-key-file", pub.toString()));
        assertNotEquals(0,
            execute("keygen", "--private-key-file", priv.toString(), "--public-key-file", pub.toString()));
    }

    /**
     * review cmd L-05: the old write was not atomic — when the second PEM write
     * failed the private key was already on disk behind the caller's back, and the
     * reported error looked like "nothing happened". Now the raw key files are
     * written atomically (CREATE_NEW) and a failed run must leave no half-written
     * pair behind.
     */
    @Test
    void keygenLeavesNoPartialPrivatePemWhenSecondWriteFails(@TempDir Path dir) throws Exception {
        Path priv = dir.resolve("private.pem");
        Path pub = dir.resolve("public");
        java.nio.file.Files.createDirectories(pub); // 冲突：pub 位置是个目录，必然写失败

        int exit = execute("keygen", "--private-key-file", priv.toString(), "--public-key-file", pub.toString(),
            "--force");

        assertNotEquals(0, exit, "public key write failure must fail the command");
        assertFalse(java.nio.file.Files.exists(priv),
            "fail-closed: the already-written private key must be cleaned up when the pair is broken");
    }

    @Test
    void keygenPrintsPlatformPermissionGuidance(@TempDir Path dir) {
        Path priv = dir.resolve("private.pem");
        Path pub = dir.resolve("public.pem");
        var outSink = new ByteArrayOutputStream();
        PrintStream originalOut = System.out;
        System.setOut(new PrintStream(outSink, true, StandardCharsets.UTF_8));
        try {
            assertEquals(0,
                execute("keygen", "--private-key-file", priv.toString(), "--public-key-file", pub.toString()));
        } finally {
            System.setOut(originalOut);
        }
        boolean posix = java.nio.file.FileSystems.getDefault().supportedFileAttributeViews().contains("posix");
        if (!posix) {
            // Windows：收紧属主权限靠用户 profile ACL，写不下 POSIX perms 时
            // 必须说明而不是静默假装收紧了
            assertTrue(outSink.toString(StandardCharsets.UTF_8).contains("icacls"),
                "non-POSIX platforms must get the icacls guidance on stdout");
        }
    }

    @Test
    void keygenOverwritesWhenForceIsPassed(@TempDir Path dir) {
        Path priv = dir.resolve("private.pem");
        Path pub = dir.resolve("public.pem");
        assertEquals(0, execute("keygen", "--private-key-file", priv.toString(), "--public-key-file", pub.toString()));
        assertEquals(0,
            execute("keygen", "--private-key-file", priv.toString(), "--public-key-file", pub.toString(), "--force"));
    }

    @Test
    void validateOnMissingFileExitsNonZero(@TempDir Path dir) {
        Path missingLicense = dir.resolve("missing.dat");
        Path publicKey = dir.resolve("public.pem");
        assertNotEquals(0,
            execute("validate", "--license", missingLicense.toString(), "--public-key-file", publicKey.toString()));
    }

    @Test
    void generateRejectsInvalidTypeWithNonZeroExit() {
        assertNotEquals(0, execute("generate", "-o", "X", "-e", "x@example.com", "--type", "BOGUS"));
    }

    @Test
    void generateRejectsPermanentLicenseWithoutMachineCode(@TempDir Path dir) {
        Path priv = dir.resolve("private.pem");
        Path pub = dir.resolve("public.pem");
        assertEquals(0, execute("keygen", "--private-key-file", priv.toString(), "--public-key-file", pub.toString()));
        assertNotEquals(0,
            execute("generate", "-o", "Acme", "-e", "a@example.com", "--private-key-file", priv.toString(),
                "--public-key-file", pub.toString(), "--output", dir.resolve("out.dat").toString()),
            "a PERMANENT license cannot be generated without a machine code");
    }

    @Test
    void generateAllowsTrialLicenseWithoutMachineCode(@TempDir Path dir) {
        Path priv = dir.resolve("private.pem");
        Path pub = dir.resolve("public.pem");
        Path lic = dir.resolve("trial.dat");
        assertEquals(0, execute("keygen", "--private-key-file", priv.toString(), "--public-key-file", pub.toString()));
        assertEquals(0,
            execute("generate", "-o", "Acme", "-e", "a@example.com", "--type", "TRIAL", "--edition", "trial",
                "--private-key-file", priv.toString(), "--public-key-file", pub.toString(), "--output",
                lic.toString()));
        assertEquals(0, execute("validate", "--license", lic.toString(), "--public-key-file", pub.toString()));
    }

    @Test
    void unknownSubcommandExitsNonZero() {
        assertNotEquals(0, execute("does-not-exist"));
    }

    @Test
    void completeRoundTripKeygenGenerateValidate(@TempDir Path dir) {
        Path priv = dir.resolve("private.pem");
        Path pub = dir.resolve("public.pem");
        Path lic = dir.resolve("license.dat");
        assertEquals(0, execute("keygen", "--private-key-file", priv.toString(), "--public-key-file", pub.toString()));
        // enterprise edition has no user cap (unlimited) - exercises the null maxUsers
        // path
        // Machine code must look like the real thing: 32 lowercase hex chars, the
        // format `machine-code` prints and `generate --machine` polices (cmd#2).
        String machineCode = "a1b2c3d4e5f6a7b8c9d0e1f2a3b4c5d6";
        assertEquals(0,
            execute("generate", "-o", "Acme", "-e", "a@example.com", "--edition", "enterprise", "--machine",
                machineCode, "--private-key-file", priv.toString(), "--public-key-file", pub.toString(), "--output",
                lic.toString()));
        assertEquals(0, execute("validate", "--license", lic.toString(), "--public-key-file", pub.toString(),
            "--machine", machineCode));
    }
}