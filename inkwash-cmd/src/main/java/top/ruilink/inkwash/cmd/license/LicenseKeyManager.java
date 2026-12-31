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
package top.ruilink.inkwash.cmd.license;

import java.math.BigInteger;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.interfaces.RSAPrivateCrtKey;
import java.security.interfaces.RSAPrivateKey;
import java.security.spec.InvalidKeySpecException;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.RSAPublicKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Arrays;
import java.util.Base64;
import java.util.Locale;

import lombok.extern.slf4j.Slf4j;

/**
 * RSA Key Manager for license generation Generates and manages RSA key pairs
 * for license signing
 *
 * @author Dyllon
 * @since 0.5.1
 */
@Slf4j
public class LicenseKeyManager {

    private static final int KEY_SIZE = 2048;

    private String privateKeyBase64;
    private String publicKeyBase64;

    private PrivateKey privateKey;
    private PublicKey publicKey;

    public LicenseKeyManager(String privateKeyBase64, String publicKeyBase64) {
        this.privateKeyBase64 = privateKeyBase64;
        this.publicKeyBase64 = publicKeyBase64;
        init();
    }

    private void init() {
        try {
            boolean hasPrivate = privateKeyBase64 != null && !privateKeyBase64.isEmpty();
            boolean hasPublic = publicKeyBase64 != null && !publicKeyBase64.isEmpty();

            if (hasPrivate && hasPublic) {
                privateKey = loadPrivateKey(privateKeyBase64);
                publicKey = loadPublicKey(publicKeyBase64);
                // L-12: signing with key A while advertising key B produces a
                // license nobody can validate, yet the old flow still exited 0.
                if (!samePublicKey(derivePublicKeyFromPrivate(privateKey), publicKey)) {
                    throw new IllegalStateException(
                        "License private/public key mismatch: the public key does not belong to the signing private key");
                }
                log.info("License RSA keys loaded from configuration");
            } else if (hasPrivate) {
                privateKey = loadPrivateKey(privateKeyBase64);
                publicKey = derivePublicKeyFromPrivate(privateKey);
                log.info("Public key derived from provided private key");
            } else if (hasPublic) {
                publicKey = loadPublicKey(publicKeyBase64);
                log.info("License public key loaded from configuration");
            } else {
                generateKeyPair();
                log.warn("Generated new RSA key pair for development. "
                    + "For production, provide license.private-key and license.public-key.");
            }
        } catch (Exception e) {
            log.error("Failed to initialize license keys", e);
            throw new RuntimeException("License key initialization failed", e);
        }
    }

    private PublicKey derivePublicKeyFromPrivate(PrivateKey privKey) throws Exception {
        BigInteger modulus;
        BigInteger publicExponent;

        if (privKey instanceof RSAPrivateCrtKey rsaPrivKey) {
            modulus = rsaPrivKey.getModulus();
            publicExponent = rsaPrivKey.getPublicExponent();
        } else {
            modulus = ((RSAPrivateKey) privKey).getModulus();
            publicExponent = new BigInteger("65537");
        }

        RSAPublicKeySpec pubSpec = new RSAPublicKeySpec(modulus, publicExponent);
        KeyFactory keyFactory = KeyFactory.getInstance("RSA");
        return keyFactory.generatePublic(pubSpec);
    }

    private static boolean samePublicKey(PublicKey derived, PublicKey configured) {
        return Arrays.equals(derived.getEncoded(), configured.getEncoded());
    }

    public void generateKeyPair() {
        try {
            KeyPairGenerator keyGen = KeyPairGenerator.getInstance("RSA");
            keyGen.initialize(KEY_SIZE);
            KeyPair pair = keyGen.generateKeyPair();
            this.privateKey = pair.getPrivate();
            this.publicKey = pair.getPublic();

            // String privateKeyStr =
            // Base64.getEncoder().encodeToString(privateKey.getEncoded());
            String publicKeyStr = Base64.getEncoder().encodeToString(publicKey.getEncoded());

            log.debug("=== Generated RSA Key Pair ===");
            log.debug("Private Key fingerprint: {}", Base64.getEncoder().encodeToString(
                Arrays.copyOf(MessageDigest.getInstance("SHA-256").digest(privateKey.getEncoded()), 8)));
            log.debug("Public Key: {}", publicKeyStr);
            log.debug("==============================");

        } catch (Exception e) {
            throw new RuntimeException("Failed to generate RSA key pair", e);
        }
    }

    private PrivateKey loadPrivateKey(String base64Key) throws Exception {
        // Handle PEM format (with headers) - strip headers and decode
        String cleanedKey = stripPemHeaders(base64Key, "PRIVATE KEY", "RSA PRIVATE KEY");
        byte[] keyBytes = Base64.getDecoder().decode(cleanedKey);

        // PKCS#8 only. Keygen produces PKCS#8 and modern OpenSSL 3 defaults to
        // it; the hand-rolled PKCS#1 ASN.1 reader used to catch the failure
        // below but was removed as a maintenance liability (cmd review #8).
        try {
            PKCS8EncodedKeySpec keySpec = new PKCS8EncodedKeySpec(keyBytes);
            KeyFactory keyFactory = KeyFactory.getInstance("RSA");
            return keyFactory.generatePrivate(keySpec);
        } catch (InvalidKeySpecException e) {
            throw new RuntimeException(
                "Failed to parse private key as PKCS#8. It may be legacy PKCS#1 (BEGIN RSA PRIVATE KEY). "
                    + "Please convert to PKCS#8 using: openssl pkcs8 -topk8 -inform PEM -in key.pem -outform PEM -nocrypt",
                e);
        }
    }

    private PublicKey loadPublicKey(String base64Key) throws Exception {
        // Handle PEM format (with headers) - strip headers and decode
        String cleanedKey = stripPemHeaders(base64Key, "PUBLIC KEY");
        byte[] keyBytes = Base64.getDecoder().decode(cleanedKey);

        X509EncodedKeySpec keySpec = new X509EncodedKeySpec(keyBytes);
        KeyFactory keyFactory = KeyFactory.getInstance("RSA");
        return keyFactory.generatePublic(keySpec);
    }

    private String stripPemHeaders(String key, String... headerTypes) {
        String cleaned = key.trim();
        // Remove PEM headers/footers if present
        for (String headerType : headerTypes) {
            String beginMarker = "-----BEGIN " + headerType + "-----";
            String endMarker = "-----END " + headerType + "-----";
            if (cleaned.contains(beginMarker)) {
                cleaned = cleaned.substring(cleaned.indexOf(beginMarker) + beginMarker.length());
                if (cleaned.contains(endMarker)) {
                    cleaned = cleaned.substring(0, cleaned.indexOf(endMarker));
                }
            }
        }
        // Remove whitespace (newlines, spaces)
        return cleaned.replaceAll("\\s+", "");
    }

    public PrivateKey getPrivateKey() {
        return privateKey;
    }

    public PublicKey getPublicKey() {
        return publicKey;
    }

    public String getPublicKeyBase64() {
        return Base64.getEncoder().encodeToString(publicKey.getEncoded());
    }

    public String getPrivateKeyBase64() {
        return Base64.getEncoder().encodeToString(privateKey.getEncoded());
    }

    /**
     * Key id embedded in the envelope {@code kid}: SHA-256 of the public key's
     * X.509 encoding, 64 lowercase hex chars. This is the same fingerprint
     * {@code validate --expect-key-fingerprint} pins, so a delivered license can be
     * traced back to the exact signing key (review cmd L-18).
     */
    public String getKeyId() {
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
