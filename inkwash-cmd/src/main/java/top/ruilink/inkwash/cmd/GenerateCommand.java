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
package top.ruilink.inkwash.cmd;

import java.io.IOException;
import java.io.Serializable;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Callable;

import picocli.CommandLine.Command;
import picocli.CommandLine.Option;

import tools.jackson.databind.json.JsonMapper;

import top.ruilink.inkwash.cmd.license.HardwareFingerprinter;
import top.ruilink.inkwash.cmd.license.LicenseConstants;
import top.ruilink.inkwash.cmd.license.LicenseData;
import top.ruilink.inkwash.cmd.license.LicenseGenerator;
import top.ruilink.inkwash.cmd.license.LicenseKeyManager;
import top.ruilink.inkwash.cmd.license.LicenseTypeConverter;

/**
 * Builds a signed license envelope {content, signature} via
 * {@link LicenseGenerator}. The private key is never accepted as a raw CLI
 * argument value: use --private-key-file <path> or the INKWASH_PRIVATE_KEY
 * environment variable.
 *
 * @author Dyllon
 * @since 0.5.1
 */
@Command(name = "generate", mixinStandardHelpOptions = true, description = "Build a signed license envelope {content, signature}. Keys come from "
    + "--private-key-file / --public-key-file paths; when omitted, the INKWASH_PRIVATE_KEY / "
    + "INKWASH_PUBLIC_KEY environment variables are used. Key files win over environment variables.")
public class GenerateCommand implements Callable<Integer> {

    @Option(names = { "-o", "--holder" }, paramLabel = "HOLDER", required = true, description = "License holder name")
    private String holder;

    @Option(names = { "-e", "--email" }, paramLabel = "EMAIL", required = true, description = "License holder email")
    private String email;

    @Option(names = { "-s",
        "--subject" }, paramLabel = "SUBJECT", description = "License subject (default: ${DEFAULT-VALUE})")
    private String subject = "Inkwash";

    @Option(names = { "-t",
        "--type" }, paramLabel = "TYPE", converter = LicenseTypeConverter.class, description = "License type: PERMANENT, TRIAL (default: ${DEFAULT-VALUE})")
    private LicenseData.LicenseType type = LicenseData.LicenseType.PERMANENT;

    @Option(names = { "-d",
        "--days" }, paramLabel = "DAYS", description = "Validity window in days, written to expirationDate for the record only "
            + "(omitted/-0 = keep type default; explicit 0 is invalid for TRIAL; TRIAL defaults to "
            + LicenseConstants.DEFAULT_TRIAL_DAYS + "). The backend does not enforce it.")
    private Integer days;

    @Option(names = { "-u", "--users" }, paramLabel = "USERS", description = "Maximum users (0 = use edition default)")
    private int maxUsers = 0;

    @Option(names = { "-m", "--machine" }, paramLabel = "CODE", description = "Machine code to bind the license to")
    private String machineCode;

    @Option(names = "--modules", split = ",", paramLabel = "MODULES", description = "Comma-separated module list embedded in the license (default: all modules for the edition)")
    private java.util.List<String> requestedModules;
    @Option(names = "--machine-auto", description = "Auto-detect the current machine code and bind the license to it")
    private boolean machineAuto;

    @Option(names = "--features", paramLabel = "FEATURES", description = "Enabled features (comma-separated)")
    private String features;

    @Option(names = "--edition", paramLabel = "EDITION", description = "License edition: personal (30 users), professional (100 users), "
        + "enterprise (unlimited), trial (" + LicenseConstants.TRIAL_MAX_USERS + " users) (default: ${DEFAULT-VALUE})")
    private String edition = "professional";

    @Option(names = "--private-key-file", paramLabel = "PATH", description = "Path to the RSA private key PEM file (or set INKWASH_PRIVATE_KEY)")
    private String privateKeyFile;

    @Option(names = "--public-key-file", paramLabel = "PATH", description = "Path to the RSA public key PEM file (or set INKWASH_PUBLIC_KEY)")
    private String publicKeyFile;

    @Option(names = "--output", paramLabel = "FILE", description = "Write the license envelope to FILE instead of stdout (refuses to overwrite unless --force)")
    private String outputFile;

    @Option(names = "--force", description = "Overwrite an existing --output file")
    private boolean force;

    @Option(names = "--json", description = "Emit one machine-readable JSON object instead of the human banner (for audit pipelines)")
    private boolean jsonOutput;

    @Override
    public Integer call() {
        try {
            // review cmd L-08: the parameter matrix is validated up front —
            // before any key handling — so contradictory options fail loudly
            // instead of minting licenses that clash with their own edition.
            String matrixEditionLower = edition.trim().toLowerCase(Locale.ROOT);
            Integer matrixEditionMaxUsers = LicenseConstants.maxUsersForEdition(matrixEditionLower);
            Integer matrixEffectiveUsers = (maxUsers == 0) ? matrixEditionMaxUsers : Integer.valueOf(maxUsers);
            if (type == LicenseData.LicenseType.TRIAL) {
                if (!"trial".equals(matrixEditionLower)) {
                    System.err
                        .println("Error: TRIAL licenses require --edition trial. Got edition: " + matrixEditionLower);
                    return 1;
                }
                if (matrixEffectiveUsers != null && matrixEffectiveUsers > LicenseConstants.TRIAL_MAX_USERS) {
                    System.err.println("Error: TRIAL licenses allow at most " + LicenseConstants.TRIAL_MAX_USERS
                        + " users. Got --users " + matrixEffectiveUsers + ".");
                    return 1;
                }
                if (days != null && days == 0) {
                    System.err.println(
                        "Error: --days 0 is not valid for TRIAL. Pass a positive number or omit --days (defaults to "
                            + LicenseConstants.DEFAULT_TRIAL_DAYS + " days).");
                    return 1;
                }
            } else if (days != null && days > 0) {
                // PERMANENT 与到期日语义冲突：按类型规则拒绝而不是静默改写
                System.err.println("Error: --type PERMANENT does not accept --days. Remove --days (or pass --days 0).");
                return 1;
            }
            if (maxUsers != 0 && !Integer.valueOf(maxUsers).equals(matrixEditionMaxUsers)) {
                System.err.println("warning: maxUsers " + maxUsers + " differs from edition default "
                    + matrixEditionMaxUsers + (matrixEditionMaxUsers == null ? " (unlimited)" : ""));
            }

            // L-13: an existing license is a delivery artefact; never replace it by
            // accident. --force is the explicit opt-in.
            Path outputPath = (outputFile == null || outputFile.isBlank()) ? null
                : Path.of(outputFile).toAbsolutePath();
            if (outputPath != null) {
                if (Files.isDirectory(outputPath)) {
                    System.err.println("Error: --output path is a directory: " + outputPath);
                    return 1;
                }
                if (Files.exists(outputPath) && !force) {
                    System.err.println("Error: output file already exists: " + outputPath);
                    System.err.println("Use --force to overwrite it.");
                    return 1;
                }
            }

            String privateKeyMaterial = resolvePrivateKey();
            String publicKeyMaterial = resolvePublicKey();
            if (privateKeyMaterial == null) {
                // Signing with a minted throwaway key used to exit 0: a forgetful
                // maintainer shipped the envelope as a success and customers could
                // never validate it. Fail here; keygen keeps its mint-new flow.
                System.err.println("Error: no private key specified (--private-key-file or INKWASH_PRIVATE_KEY).");
                System.err.println("Use the keygen command to create a key pair, then pass the private key file.");
                return 1;
            }
            LicenseKeyManager keyManager = new LicenseKeyManager(privateKeyMaterial, publicKeyMaterial);

            // Handle --machine-auto: auto-detect machine code
            String effectiveMachineCode = machineCode;
            if (machineAuto) {
                if (effectiveMachineCode != null && !effectiveMachineCode.isEmpty()) {
                    System.err.println("Warning: both --machine and --machine-auto specified. Using --machine value.");
                } else {
                    // L-17: one enumeration feeds both the code and the diagnostics.
                    var fingerprint = HardwareFingerprinter.fingerprint();
                    effectiveMachineCode = fingerprint.machineCode();
                    System.out.println("Auto-detected machine code: " + effectiveMachineCode);
                    // Same diagnostics as the machine-code command (cmd #3): the
                    // signer should see what the code is made of before binding
                    // a PERMANENT license to it.
                    System.out.println("Fingerprint source: " + fingerprint.source());
                    MachineCodeCommand.warnOnWeakFingerprint(System.err, fingerprint);
                }
            }

            // Normalize and validate the machine code before vouching for it: the
            // verifier compares the string case-sensitively, so uppercase, padded
            // or colon-separated input would mint a license that can never bind
            // (cmd#2). Codes minted by `machine-code` are 32 lowercase hex chars.
            if (effectiveMachineCode != null && !effectiveMachineCode.isEmpty()) {
                String normalized = effectiveMachineCode.trim().toLowerCase(Locale.ROOT);
                if (!normalized.matches("[0-9a-f]{32}")) {
                    System.err.println("Error: --machine CODE must be the 32-character lowercase hex machine "
                        + "code printed by the machine-code command. Got: " + effectiveMachineCode.trim());
                    return 1;
                }
                effectiveMachineCode = normalized;
            }

            // Every non-TRIAL license must carry a machine code, otherwise the
            // verifiers reject it. Fail here rather than mint an unusable license.
            if (type != LicenseData.LicenseType.TRIAL
                && (effectiveMachineCode == null || effectiveMachineCode.isEmpty())) {
                System.err.println(
                    "Error: " + type + " licenses require a machine code. Pass --machine CODE or --machine-auto.");
                return 1;
            }

            // 0 keeps its documented meaning (version default / permanent); a
            // negative value would sign meaningless data into the license (cmd#6).
            if (maxUsers < 0) {
                System.err.println("Error: --users must be >= 0 (0 = edition default). Got: " + maxUsers);
                return 1;
            }
            if (days != null && days < 0) {
                System.err.println("Error: --days must be >= 0 (omit for the type default). Got: " + days);
                return 1;
            }

            String editionLower = edition.trim().toLowerCase(Locale.ROOT);
            Integer editionMaxUsers = LicenseConstants.maxUsersForEdition(editionLower);
            Integer effectiveMaxUsers = (maxUsers == 0) ? editionMaxUsers : Integer.valueOf(maxUsers);

            // review cmd L-07: the module list is a first-class license field —
            // default to the edition's modules, or take an explicit --modules
            // list (normalized, canonical order preserved down the line).
            List<String> modules;
            if (requestedModules == null || requestedModules.isEmpty()) {
                modules = LicenseConstants.modulesForEdition(editionLower);
            } else {
                modules = requestedModules.stream().map(m -> m.trim().toLowerCase(Locale.ROOT))
                    .filter(m -> !m.isEmpty()).toList();
            }

            int effectiveDays = (days == null) ? 0 : days;
            if (effectiveDays <= 0 && type == LicenseData.LicenseType.TRIAL) {
                effectiveDays = LicenseConstants.DEFAULT_TRIAL_DAYS;
            }

            // Build extra map (features only; modules live as a top-level field)
            var extra = new HashMap<String, Serializable>();
            if (features != null && !features.isEmpty()) {
                extra.put("features", new ArrayList<>(List.of(features.split(","))));
            }

            var builder = LicenseData.builder().subject(subject).holder(holder).email(email)
                .issuedDate(LocalDateTime.now()).type(type).maxUsers(effectiveMaxUsers).edition(editionLower)
                .modules(modules).machineCode(effectiveMachineCode).version(1);

            if (effectiveDays > 0) {
                builder.expirationDate(LocalDateTime.now().plusDays(effectiveDays));
            }
            if (!extra.isEmpty()) {
                builder.extra(extra);
            }

            LicenseData data = builder.build();

            LicenseGenerator generator = new LicenseGenerator(keyManager);
            String license = generator.generateLicense(data);

            // Write before printing so a failed write is reported as a failure, and
            // atomically so an interrupted run never leaves a truncated licence.
            if (outputPath != null) {
                writeAtomically(outputPath, license + "\n");
            }

            if (jsonOutput) {
                printJson(data, outputPath, outputPath == null ? license : null, publicKeyMaterial, keyManager);
                return 0;
            }

            System.out.println();
            System.out.println("======================================");
            System.out.println("  License Generated Successfully!");
            System.out.println("======================================");
            System.out.println();
            System.out.println("Subject: " + subject);
            System.out.println("Holder: " + holder);
            System.out.println("Email: " + email);
            System.out.println("Type: " + type);
            System.out.println("Edition: " + editionLower);
            System.out.println("Max Users: " + (effectiveMaxUsers == null ? "Unlimited" : effectiveMaxUsers));
            System.out.println("Modules: " + String.join(", ", modules));
            if (effectiveMachineCode != null) {
                System.out.println("Machine Code: " + effectiveMachineCode);
            }
            System.out.println();

            if (outputPath != null) {
                System.out.println("License written to: " + outputPath);
            } else {
                System.out.println("--- LICENSE STRING ---");
                System.out.println(license);
                System.out.println("--- END LICENSE ---");
            }
            System.out.println();

            if (publicKeyMaterial == null) {
                System.out.println("--- PUBLIC KEY (embed in inkwash-api) ---");
                System.out.println(keyManager.getPublicKeyBase64());
                System.out.println("--- END PUBLIC KEY ---");
            }

            return 0;
        } catch (Exception e) {
            // L-15: one catch, and the cause chain is printed. The PKCS#1
            // conversion hint lives in the cause and used to be swallowed.
            System.err.println("Error generating license: " + describe(e));
            return 1;
        }
    }

    /**
     * L-20: one JSON object on stdout, suitable for signing audit pipelines. Human
     * banners are suppressed so the output stays parseable.
     */
    private void printJson(LicenseData data, Path outputPath, String license, String publicKeyMaterial,
        LicenseKeyManager keyManager) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("subject", data.subject());
        out.put("holder", data.holder());
        out.put("email", data.email());
        out.put("type", data.type());
        out.put("edition", data.edition());
        out.put("maxUsers", data.maxUsers());
        out.put("modules", data.modules());
        out.put("machineCode", data.machineCode());
        out.put("issuedDate", data.issuedDate());
        out.put("expirationDate", data.expirationDate());
        out.put("license", license);
        out.put("output", outputPath == null ? null : outputPath.toString());
        out.put("keyId", keyManager.getKeyId());
        out.put("publicKey", publicKeyMaterial == null ? keyManager.getPublicKeyBase64() : null);
        try {
            System.out.println(JsonMapper.builder().build().writeValueAsString(out));
        } catch (Exception e) {
            throw new IllegalStateException("Failed to render --json output", e);
        }
    }

    /**
     * Write via a sibling temp file + move, so readers never see a partial file.
     */
    private static void writeAtomically(Path target, String content) throws IOException {
        Path absolute = target.toAbsolutePath();
        Path temp = Files.createTempFile(absolute.getParent(), ".license-", ".tmp");
        try {
            Files.writeString(temp, content, StandardCharsets.UTF_8);
            try {
                Files.move(temp, absolute, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temp, absolute, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    /** Distinct messages along the cause chain, so wrapped guidance is visible. */
    private static String describe(Throwable error) {
        StringBuilder sb = new StringBuilder();
        Throwable current = error;
        while (current != null) {
            String message = current.getMessage();
            if (message != null && !message.isBlank() && sb.indexOf(message) < 0) {
                if (sb.length() > 0) {
                    sb.append(": ");
                }
                sb.append(message);
            }
            current = current.getCause();
        }
        return sb.length() == 0 ? error.getClass().getSimpleName() : sb.toString();
    }

    private String resolvePrivateKey() {
        if (privateKeyFile != null && !privateKeyFile.isBlank()) {
            return readFile(privateKeyFile, "private key");
        }
        String env = System.getenv("INKWASH_PRIVATE_KEY");
        if (env != null && !env.isBlank()) {
            return env;
        }
        return null;
    }

    private String resolvePublicKey() {
        if (publicKeyFile != null && !publicKeyFile.isBlank()) {
            return readFile(publicKeyFile, "public key");
        }
        String env = System.getenv("INKWASH_PUBLIC_KEY");
        if (env != null && !env.isBlank()) {
            return env;
        }
        return null;
    }

    private static String readFile(String path, String what) {
        try {
            return Files.readString(Path.of(path)).trim();
        } catch (IOException e) {
            throw new IllegalStateException("Failed to read " + what + " file: " + path, e);
        }
    }
}
