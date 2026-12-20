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

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;
import java.util.List;

import org.springframework.stereotype.Component;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import jakarta.annotation.PostConstruct;
import lombok.Builder;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;
import top.ruilink.inkwash.base.support.i18n.LocaleUtil;

/**
 * License signature, machine-binding and expiration validator.
 *
 * @author Dyllon
 * @since 0.5.1
 */
@Slf4j
@Component
public class LicenseValidator {

    /** Envelope schema understood by this validator; mirrors the CLI verifier. */
    private static final int SUPPORTED_ENVELOPE_VERSION = 1;

    /** Signature algorithm understood by both the API and the CLI verifier. */
    private static final String SIGNATURE_ALGORITHM = "SHA256withRSA";

    private final LicenseProperties licenseProperties;

    private PublicKey publicKey;
    private final JsonMapper objectMapper;

    public LicenseValidator(LicenseProperties licenseProperties) {
        this.licenseProperties = licenseProperties;
        this.objectMapper = JsonMapper.builder().build();
    }

    @PostConstruct
    public void init() {
        String configuredKey = licenseProperties.getPublicKey();
        if (configuredKey != null && !configuredKey.isEmpty()) {
            try {
                byte[] keyBytes = Base64.getDecoder().decode(configuredKey);
                X509EncodedKeySpec keySpec = new X509EncodedKeySpec(keyBytes);
                KeyFactory keyFactory = KeyFactory.getInstance("RSA");
                this.publicKey = keyFactory.generatePublic(keySpec);
                log.info("License public key loaded from configuration");
            } catch (Exception e) {
                log.error("Failed to load license public key", e);
            }
        } else {
            log.warn("No license public key configured - license validation will fail");
        }
    }

    /**
     * Verify a license string
     */
    public LicenseVerifyResult verify(String licenseString, String machineCode) {
        if (licenseString == null || licenseString.trim().isEmpty()) {
            return LicenseVerifyResult.error("License string is empty", VerifyStatus.EMPTY);
        }

        if (publicKey == null) {
            return LicenseVerifyResult.error("License public key not configured", VerifyStatus.ERROR);
        }

        try {
            // Step 1: Decode Base64
            byte[] licenseBytes = Base64.getDecoder().decode(licenseString.trim());
            String licenseJson = new String(licenseBytes, StandardCharsets.UTF_8);

            // Step 2: Parse JSON to get content and signature
            LicenseFile licenseFile = objectMapper.readValue(licenseJson, LicenseFile.class);

            if (licenseFile.getContent() == null || licenseFile.getSignature() == null) {
                return LicenseVerifyResult.error("Invalid license file structure", VerifyStatus.INVALID_FORMAT);
            }

            // L-18 parity with the CLI verifier: optional envelope metadata is
            // accepted only when this validator understands it. Unknown fields
            // stay ignored, but a present unsupported version or algorithm must
            // fail closed instead of being parsed with today's semantics.
            if (licenseFile.getVersion() != null && licenseFile.getVersion() > SUPPORTED_ENVELOPE_VERSION) {
                return LicenseVerifyResult.error("Unsupported license envelope version: " + licenseFile.getVersion(),
                    VerifyStatus.INVALID_FORMAT);
            }
            if (licenseFile.getAlg() != null && !SIGNATURE_ALGORITHM.equalsIgnoreCase(licenseFile.getAlg())) {
                return LicenseVerifyResult.error("Unsupported license signature algorithm: " + licenseFile.getAlg(),
                    VerifyStatus.INVALID_FORMAT);
            }

            // Step 3: Verify signature
            boolean signatureValid = verifySignature(licenseFile.getContent(), licenseFile.getSignature());
            if (!signatureValid) {
                log.warn("License signature verification failed");
                return LicenseVerifyResult.error("License signature verification failed",
                    VerifyStatus.INVALID_SIGNATURE);
            }

            // Step 4: Decode and parse content
            byte[] contentBytes = Base64.getDecoder().decode(licenseFile.getContent());
            String contentJson = new String(contentBytes, StandardCharsets.UTF_8);

            LicenseData licenseData = parseLicenseData(contentJson);

            // Fail closed on a missing type or unknown schema version.
            if (licenseData.getType() == null) {
                return LicenseVerifyResult.error("Invalid license: missing license type", VerifyStatus.INVALID_FORMAT);
            }
            if (licenseData.getVersion() != null && licenseData.getVersion() > 1) {
                return LicenseVerifyResult.error("Unsupported license version: " + licenseData.getVersion(),
                    VerifyStatus.INVALID_FORMAT);
            }

            // Step 5: Verify machine code binding, required for every non-TRIAL license
            if (licenseData.isMachineBound()) {
                if (machineCode == null) {
                    log.warn("License requires machine code but none provided");
                    return LicenseVerifyResult.error("License requires machine code binding",
                        VerifyStatus.MACHINE_MISMATCH);
                }
                if (!licenseData.verifyMachineCode(machineCode)) {
                    log.warn("Machine code mismatch");
                    return LicenseVerifyResult.error("Machine code mismatch - license bound to different machine",
                        VerifyStatus.MACHINE_MISMATCH);
                }
            } else if (licenseData.getType() != LicenseData.LicenseType.TRIAL) {
                log.warn("License carries no machine code but its type is {}", licenseData.getType());
                return LicenseVerifyResult.error("License must be bound to a machine code",
                    VerifyStatus.MACHINE_MISMATCH);
            }

            // Step 6: Verify expiration date. A null expirationDate denotes a
            // permanent license; any set date is enforced against local wall time.
            if (licenseData.isExpired()) {
                log.warn("License expired at {}", licenseData.getExpirationDate());
                return LicenseVerifyResult.error("License expired at " + licenseData.getExpirationDate(),
                    VerifyStatus.EXPIRED);
            }

            // All checks passed
            log.info("License verified successfully for: {}", licenseData.getHolder());
            return LicenseVerifyResult.builder().success(true).status(VerifyStatus.VALID).message("License is valid")
                .licenseData(licenseData).build();

        } catch (IllegalArgumentException e) {
            log.error("Invalid Base64 encoding in license", e);
            return LicenseVerifyResult.error("Invalid license encoding", VerifyStatus.INVALID_FORMAT);
        } catch (JacksonException e) {
            log.error("Failed to parse license JSON", e);
            return LicenseVerifyResult.error("Invalid license JSON format", VerifyStatus.INVALID_FORMAT);
        } catch (Exception e) {
            log.error("Unexpected error during license verification", e);
            return LicenseVerifyResult.error("License verification failed: " + e.getMessage(), VerifyStatus.ERROR);
        }
    }

    /**
     * Verify a license without supplying a machine code, which is only accepted for
     * TRIAL licenses
     */
    public LicenseVerifyResult verify(String licenseString) {
        return verify(licenseString, null);
    }

    /**
     * Verify RSA signature
     */
    private boolean verifySignature(String content, String signatureBase64) {
        try {
            Signature signature = Signature.getInstance("SHA256withRSA");
            signature.initVerify(publicKey);
            signature.update(content.getBytes(StandardCharsets.UTF_8));
            byte[] signatureBytes = Base64.getDecoder().decode(signatureBase64);
            return signature.verify(signatureBytes);
        } catch (Exception e) {
            log.error("Signature verification error", e);
            return false;
        }
    }

    /**
     * Parse license data from JSON content
     */
    private LicenseData parseLicenseData(String contentJson) throws JacksonException {
        LicenseData licenseData = objectMapper.readValue(contentJson, LicenseData.class);

        // Validate required fields
        if (licenseData.getHolder() == null || licenseData.getIssuedDate() == null) {
            throw new IllegalArgumentException("Invalid license: missing required fields (holder, issuedDate)");
        }

        // Extract modules from extra if not directly present
        if (licenseData.getModules() == null && licenseData.getExtra() != null) {
            Object modulesObj = licenseData.getExtra().get("modules");
            if (modulesObj instanceof List) {
                @SuppressWarnings("unchecked")
                List<String> modules = (List<String>) modulesObj;
                licenseData.setModules(modules);
            }
        }

        return licenseData;
    }

    /**
     * Get public key for client embedding
     */
    public String getPublicKeyBase64() {
        return licenseProperties.getPublicKey();
    }

    /**
     * Read the deployed license.dat from the classpath
     */
    public String getConfiguredLicense() {
        try (var in = getClass().getClassLoader().getResourceAsStream("license.dat")) {
            if (in == null) {
                log.error("license.dat not found on classpath");
                return null;
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8).trim();
        } catch (IOException e) {
            log.error("Failed to read license.dat from classpath", e);
            return null;
        }
    }

    /**
     * User-friendly warning message for frontend display, resolved through i18n.
     */
    public static String getWarningMessage(String status, String originalMessage) {
        return switch (status) {
        case "NO_LICENSE" -> LocaleUtil.getValue("error.license.no_license");
        case "INVALID_SIGNATURE" -> LocaleUtil.getValue("error.license.invalid_signature");
        case "MACHINE_MISMATCH" -> LocaleUtil.getValue("error.license.machine_mismatch");
        case "EXPIRED" -> LocaleUtil.getValue("error.license.expired");
        default -> LocaleUtil.getValue("error.license.verify_failed", (Object) originalMessage);
        };
    }

    /**
     * Localized edition label used in tier-exceeded messages.
     */
    public static String getEditionLabel(String edition) {
        return switch (edition) {
        case "personal" -> LocaleUtil.getValue("error.license.edition.personal");
        case "professional" -> LocaleUtil.getValue("error.license.edition.professional");
        case "enterprise" -> LocaleUtil.getValue("error.license.edition.enterprise");
        case "trial" -> LocaleUtil.getValue("error.license.edition.trial");
        default -> edition;
        };
    }

    /**
     * License file structure. Newer CLI releases add version/alg/kid to the
     * envelope; unknown fields are ignored, but known fields must match the CLI
     * verifier's supported values.
     */
    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class LicenseFile {
        private String content;
        private String signature;
        private Integer version;
        private String alg;
        private String kid;
    }

    /**
     * Verification status enum
     */
    public enum VerifyStatus {
        VALID, INVALID_SIGNATURE, MACHINE_MISMATCH, INVALID_FORMAT, EMPTY, EXPIRED, ERROR
    }

    /**
     * Verification result DTO
     */
    @Data
    @Builder
    public static class LicenseVerifyResult {
        private boolean success;
        private VerifyStatus status;
        private String message;
        private LicenseData licenseData;

        public static LicenseVerifyResult error(String message, VerifyStatus status) {
            return LicenseVerifyResult.builder().success(false).status(status).message(message).build();
        }
    }
}
