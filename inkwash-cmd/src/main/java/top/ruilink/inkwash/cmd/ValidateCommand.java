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

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.PublicKey;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Callable;

import picocli.CommandLine.Command;
import picocli.CommandLine.Option;
import top.ruilink.inkwash.cmd.license.HardwareFingerprinter;
import top.ruilink.inkwash.cmd.license.LicenseData;
import top.ruilink.inkwash.cmd.license.LicenseKeyManager;
import top.ruilink.inkwash.cmd.license.LicenseVerifier;

/**
 * Verifies a license file exactly as the inkwash-api backend does: Base64
 * envelope {content, signature}, SHA256withRSA signature over the base64
 * content, then content parsing and optional machine-code binding. Exits
 * non-zero on any failure.
 *
 * @author Dyllon
 * @since 0.5.1
 */
@Command(name = "validate", mixinStandardHelpOptions = true, description = "Verify a license file (as the inkwash-api backend does)")
public class ValidateCommand implements Callable<Integer> {

    @Option(names = "--license", paramLabel = "FILE", required = true, description = "Path to the license file")
    private String licenseFile;

    @Option(names = "--public-key-file", paramLabel = "PATH", description = "Path to the RSA public key PEM file (or set INKWASH_PUBLIC_KEY)")
    private String publicKeyFile;

    @Option(names = { "-m",
        "--machine" }, paramLabel = "CODE", description = "Expected machine code for machine-bound licenses")
    private String machineCode;

    /**
     * review cmd L-09: pin the trusted signing key. When given, the trusted public
     * key's fingerprint must match, otherwise validation fails closed — a valid
     * signature under a *different* key does not prove official signing.
     */
    @Option(names = "--expect-key-fingerprint", paramLabel = "HEX", description = "Fail closed unless the trusted public key fingerprint matches this 64-char lowercase hex")
    private String expectedKeyFingerprint;

    @Override
    public Integer call() {
        try {
            String publicKeyMaterial = resolvePublicKey();
            if (publicKeyMaterial == null) {
                System.err
                    .println("Error: no public key provided. Use --public-key-file <path> or set INKWASH_PUBLIC_KEY.");
                return 1;
            }

            String license = Files.readString(Path.of(licenseFile)).trim();
            if (license.isEmpty()) {
                System.err.println("Error: license file is empty: " + licenseFile);
                return 1;
            }

            LicenseKeyManager keyManager = new LicenseKeyManager(null, publicKeyMaterial);
            var verifier = new LicenseVerifier(keyManager.getPublicKey());
            // L-10: case/whitespace slop in --machine must not cause a false
            // mismatch; the signer already normalizes machine codes.
            String expectedMachineCode = normalizeMachineCode(machineCode);
            LicenseVerifier.Result result = verifier.verify(license, expectedMachineCode);
            if (!result.valid() && expectedMachineCode == null
                && result.error() == LicenseVerifier.Error.MACHINE_REQUIRED) {
                // Target-machine self-check: the CLI knows the local code, so bind
                // to it instead of a false negative (cmd review #5). An explicit
                // --machine always wins and a wrong code still fails below.
                expectedMachineCode = HardwareFingerprinter.machineCode();
                System.out.println("Using this machine's code: " + expectedMachineCode);
                result = verifier.verify(license, expectedMachineCode);
            }

            if (!result.valid()) {
                System.err.println("License validation failed: " + result.message());
                return 1;
            }

            // review cmd L-09: print the trust root openly and let delivery pin
            // it. The fingerprint is over the X.509 encoding (same bytes the
            // backend can hash from its configured key).
            String fingerprint = keyFingerprint(keyManager.getPublicKey());
            System.out.println("Public key fingerprint (sha256): " + fingerprint);
            if (expectedKeyFingerprint != null && !expectedKeyFingerprint.isBlank()) {
                if (!fingerprint.equals(expectedKeyFingerprint.trim().toLowerCase(Locale.ROOT))) {
                    System.err.println("Error: public key fingerprint mismatch.");
                    System.err.println("  expected: " + expectedKeyFingerprint.trim().toLowerCase(Locale.ROOT));
                    System.err.println("  actual  : " + fingerprint);
                    System.err.println("The public key you are verifying with is not the pinned trusted key.");
                    return 1;
                }
            }

            LicenseData data = result.data();
            System.out.println("License is valid: " + result.message());
            System.out.println("Subject: " + data.subject());
            System.out.println("Holder: " + data.holder());
            System.out.println("Email: " + data.email());
            System.out.println("Type: " + data.type());
            System.out.println("Edition: " + data.edition());
            System.out.println("Max Users: " + (data.maxUsers() == null ? "Unlimited" : data.maxUsers()));
            System.out
                .println("Modules: " + String.join(", ", data.modules() == null ? List.<String>of() : data.modules()));
            System.out.println("Machine Bound: " + (data.machineCode() == null ? "No" : data.machineCode()));
            System.out.println("Issued At: " + data.issuedDate());
            // L-01: expirationDate is recorded, never enforced. Printing a bare
            // date used to read like an enforceable expiry.
            System.out.println("Expires At: " + (data.expirationDate() == null ? "Not set" : data.expirationDate())
                + " (recorded only; not enforced)");
            return 0;
        } catch (IOException e) {
            System.err.println("Error reading license file: " + licenseFile + " (" + e.getMessage() + ")");
            return 1;
        } catch (Exception e) {
            System.err.println("License validation failed: " + e.getMessage());
            return 1;
        }
    }

    private static String normalizeMachineCode(String machineCode) {
        return machineCode == null || machineCode.isBlank() ? null : machineCode.trim().toLowerCase(Locale.ROOT);
    }

    private String resolvePublicKey() {
        if (publicKeyFile != null && !publicKeyFile.isBlank()) {
            try {
                return Files.readString(Path.of(publicKeyFile)).trim();
            } catch (IOException e) {
                throw new IllegalStateException("Failed to read public key file: " + publicKeyFile, e);
            }
        }
        String env = System.getenv("INKWASH_PUBLIC_KEY");
        if (env != null && !env.isBlank()) {
            return env;
        }
        return null;
    }

    /** SHA-256 of the public key's X.509 encoding, as 64 lowercase hex chars. */
    private static String keyFingerprint(PublicKey publicKey) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(publicKey.getEncoded());
            StringBuilder sb = new StringBuilder(64);
            for (byte b : hash) {
                sb.append(String.format(Locale.ROOT, "%02x", b));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }
}
