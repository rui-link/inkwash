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
package top.ruilink.inkwash.cmd.license;

import java.nio.charset.StandardCharsets;
import java.security.PublicKey;
import java.time.LocalDateTime;
import java.security.Signature;
import java.util.Base64;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/**
 * Standalone license verifier mirroring the inkwash-api backend logic
 * (top.ruilink.inkwash.security.license.LicenseValidator): Base64 envelope
 * {content, signature}, SHA256withRSA over the UTF-8 bytes of the base64
 * content, then content parsing, the machine-code binding check (required for
 * every non-TRIAL license) and the expiration date check.
 *
 * <p>
 * The envelope may also carry {@code version}, {@code alg} and {@code kid}
 * (review cmd L-18). They are optional so licenses minted before the envelope
 * was versioned keep validating, but a present and unsupported value fails
 * closed. Callers decide control flow on {@link Result#error()} rather than on
 * message text (review cmd L-11).
 *
 * @author Dyllon
 * @since 0.5.1
 */
public class LicenseVerifier {

    /** Envelope schema understood by this verifier. */
    public static final int SUPPORTED_ENVELOPE_VERSION = 1;

    /** Content schema understood by this verifier. */
    public static final int SUPPORTED_CONTENT_VERSION = 1;

    private static final String SIGNATURE_ALGORITHM = "SHA256withRSA";

    /** Stable machine-readable failure reasons. */
    public enum Error {
        EMPTY, NO_PUBLIC_KEY, INVALID_STRUCTURE, INVALID_SIGNATURE, INVALID_CONTENT, INVALID_TYPE, MACHINE_REQUIRED,
        MACHINE_MISMATCH, NOT_MACHINE_BOUND, UNSUPPORTED_ALGORITHM, UNSUPPORTED_VERSION, INVALID_ENCODING, INVALID_JSON,
        EXPIRED, FAILED
    }

    /** Immutable verification outcome. */
    public record Result(boolean valid, String message, LicenseData data, Error error) {
        public static Result error(Error error, String message) {
            return new Result(false, message, null, error);
        }

        public static Result success(String message, LicenseData data) {
            return new Result(true, message, data, null);
        }
    }

    private final PublicKey publicKey;
    private final JsonMapper objectMapper;

    public LicenseVerifier(PublicKey publicKey) {
        this.publicKey = publicKey;
        this.objectMapper = JsonMapper.builder().build();
    }

    /**
     * Verify a license string. A machine-bound license is rejected when
     * {@code machineCode} is absent, and a non-TRIAL license without a bound
     * machine code is always rejected, exactly as the backend does.
     */
    public Result verify(String licenseString, String machineCode) {
        if (licenseString == null || licenseString.isBlank()) {
            return Result.error(Error.EMPTY, "License string is empty");
        }
        if (publicKey == null) {
            return Result.error(Error.NO_PUBLIC_KEY, "License public key not configured");
        }
        try {
            byte[] licenseBytes = Base64.getDecoder().decode(licenseString.trim());
            String licenseJson = new String(licenseBytes, StandardCharsets.UTF_8);

            LicenseFile licenseFile = objectMapper.readValue(licenseJson, LicenseFile.class);
            if (licenseFile.content() == null || licenseFile.signature() == null) {
                return Result.error(Error.INVALID_STRUCTURE, "Invalid license file structure");
            }
            if (licenseFile.version() != null && licenseFile.version() > SUPPORTED_ENVELOPE_VERSION) {
                return Result.error(Error.UNSUPPORTED_VERSION,
                    "Unsupported license envelope version: " + licenseFile.version());
            }
            if (licenseFile.alg() != null && !SIGNATURE_ALGORITHM.equalsIgnoreCase(licenseFile.alg())) {
                return Result.error(Error.UNSUPPORTED_ALGORITHM,
                    "Unsupported license signature algorithm: " + licenseFile.alg());
            }

            if (!verifySignature(licenseFile.content(), licenseFile.signature())) {
                return Result.error(Error.INVALID_SIGNATURE, "License signature verification failed");
            }

            byte[] contentBytes = Base64.getDecoder().decode(licenseFile.content());
            String contentJson = new String(contentBytes, StandardCharsets.UTF_8);
            LicenseData licenseData = objectMapper.readValue(contentJson, LicenseData.class);

            if (licenseData == null || licenseData.holder() == null || licenseData.issuedDate() == null) {
                return Result.error(Error.INVALID_CONTENT,
                    "Invalid license: missing required fields (holder, issuedDate)");
            }
            // L-19: a missing type used to be treated like "not TRIAL", which let a
            // machine-bound license with no type through. An unknown content version
            // is rejected instead of being parsed with today's field semantics.
            if (licenseData.type() == null) {
                return Result.error(Error.INVALID_TYPE, "Invalid license: missing license type");
            }
            if (licenseData.version() > SUPPORTED_CONTENT_VERSION) {
                return Result.error(Error.UNSUPPORTED_VERSION,
                    "Unsupported license content version: " + licenseData.version());
            }

            boolean machineCodePresent = licenseData.machineCode() != null && !licenseData.machineCode().isEmpty();
            if (!machineCodePresent) {
                if (licenseData.type() != LicenseData.LicenseType.TRIAL) {
                    return Result.error(Error.NOT_MACHINE_BOUND, "License must be bound to a machine code");
                }
            } else {
                if (machineCode == null || machineCode.isEmpty()) {
                    return Result.error(Error.MACHINE_REQUIRED, "License requires machine code binding");
                }
                if (!licenseData.machineCode().equals(machineCode)) {
                    return Result.error(Error.MACHINE_MISMATCH,
                        "Machine code mismatch - license bound to different machine");
                }
            }

            if (licenseData.expirationDate() != null && !LocalDateTime.now().isBefore(licenseData.expirationDate())) {
                return Result.error(Error.EXPIRED, "License expired at " + licenseData.expirationDate());
            }

            return Result.success("License is valid", licenseData);
        } catch (IllegalArgumentException e) {
            return Result.error(Error.INVALID_ENCODING, "Invalid license encoding: " + e.getMessage());
        } catch (JacksonException e) {
            return Result.error(Error.INVALID_JSON, "Invalid license JSON format: " + e.getMessage());
        } catch (Exception e) {
            return Result.error(Error.FAILED, "License verification failed: " + e.getMessage());
        }
    }

    private boolean verifySignature(String content, String signatureBase64) {
        try {
            Signature signature = Signature.getInstance(SIGNATURE_ALGORITHM);
            signature.initVerify(publicKey);
            signature.update(content.getBytes(StandardCharsets.UTF_8));
            byte[] signatureBytes = Base64.getDecoder().decode(signatureBase64);
            return signature.verify(signatureBytes);
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * Envelope structure same field names as the backend, plus the optional
     * algorithm/key-id/version metadata. Unknown fields are ignored so a newer
     * producer cannot make an older verifier reject an otherwise valid license.
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    private record LicenseFile(String content, String signature, Integer version, String alg, String kid) {
    }
}
