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
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import top.ruilink.inkwash.security.license.LicenseValidator.LicenseVerifyResult;

/**
 * Verifies the bundled trial license against the public key that
 * {@code application.yaml} actually embeds.
 *
 * <p>
 * The CLI has its own verifier, so a green CLI run proves nothing about the
 * running application: it could be validating against a different key, or the
 * key in {@code license.public-key} could have drifted from the one that signed
 * the file. This test closes that gap by using the application's own
 * {@link LicenseValidator}, wired from the real configuration.
 *
 * <p>
 * The trial license is read from the classpath, because the repository ships
 * one: a fresh clone must run the complete system without a manual
 * licence-issuance step. Reading it here rather than from {@code docs/} also
 * means this test genuinely executes in a clean checkout instead of skipping,
 * so a key that drifts out of sync with the shipped file fails the build.
 */
@SpringBootTest
@DisplayName("随包附带的 trial license 可被应用校验")
class TrialLicenseVerificationSpec {

    private static final String EXPECTED_EMAIL = "trial@ruilink.top";

    @Autowired
    private LicenseValidator validator;

    @Autowired
    private LicenseProperties licenseProperties;

    private String trialLicense;

    @BeforeEach
    void loadLicense() throws Exception {
        try (InputStream in = TrialLicenseVerificationSpec.class.getClassLoader().getResourceAsStream("license.dat")) {
            assertNotNull(in, "仓库应随包附带试用授权，使新用户 clone 后无需手工步骤即可体验完整功能");
            trialLicense = new String(in.readAllBytes(), StandardCharsets.UTF_8).trim();
        }
    }

    private String withEnvelope(java.util.function.Consumer<tools.jackson.databind.node.ObjectNode> mutation)
        throws Exception {
        var mapper = tools.jackson.databind.json.JsonMapper.builder().build();
        String envelopeJson = new String(java.util.Base64.getDecoder().decode(trialLicense), StandardCharsets.UTF_8);
        var envelope = (tools.jackson.databind.node.ObjectNode) mapper.readTree(envelopeJson);
        mutation.accept(envelope);
        return java.util.Base64.getEncoder().encodeToString(mapper.writeValueAsBytes(envelope));
    }

    @Test
    @DisplayName("配置中的公钥能验证 trial license 签名")
    void signatureVerifiesAgainstConfiguredPublicKey() {
        LicenseVerifyResult result = validator.verify(trialLicense, null);

        assertTrue(result.isSuccess(), "校验应通过，实际状态：" + result.getStatus() + " / " + result.getMessage());
        assertEquals(LicenseValidator.VerifyStatus.VALID, result.getStatus());
        assertEquals(EXPECTED_EMAIL, result.getLicenseData().getEmail());
    }

    @Test
    @DisplayName("license 不绑定机器码 —— 在任意机器上均可校验")
    void licenseIsNotMachineBound() {
        LicenseVerifyResult result = validator.verify(trialLicense, null);

        assertTrue(result.isSuccess());
        assertNull(result.getLicenseData().getMachineCode(), "trial license 不应携带机器码");
        assertFalse(result.getLicenseData().isMachineBound(), "trial license 不应是机器绑定的");
    }

    @Test
    @DisplayName("类型为 TRIAL，档位与用户上限符合试用约定")
    void licenseIsTrialTiered() {
        LicenseData data = validator.verify(trialLicense, null).getLicenseData();

        assertEquals(LicenseData.LicenseType.TRIAL, data.getType());
        assertEquals("trial", data.getEdition());
        assertEquals(Integer.valueOf(10), data.getMaxUsers());
        assertEquals(java.time.LocalDateTime.of(2036, 12, 31, 23, 59, 59), data.getExpirationDate(),
            "随包试用授权的到期日应为 2036-12-31");
    }

    @Test
    @DisplayName("即使传入任意机器码也照样通过（证明未绑定，而非恰好匹配）")
    void anyMachineCodeStillPasses() {
        LicenseVerifyResult withGarbage = validator.verify(trialLicense, "deadbeefdeadbeefdeadbeefdeadbeef");

        assertTrue(withGarbage.isSuccess(), "未绑定的 license 不应因机器码不匹配而失败：" + withGarbage.getStatus());
    }

    @Test
    @DisplayName("应用确实读到了非空的公钥配置")
    void publicKeyIsConfigured() {
        String configured = licenseProperties.getPublicKey();

        assertTrue(configured != null && !configured.isBlank(), "license.public-key 未配置，validate 会返回 ERROR 而非 VALID");
    }

    /**
     * newer CLI releases stamp version/alg/kid (and possibly more) into the
     * envelope. An older API must ignore unknown envelope fields instead of
     * rejecting a license whose signature is still valid.
     */
    @Test
    @DisplayName("信封新增/未知字段不影响 API 校验")
    void unknownEnvelopeFieldsAreIgnored() throws Exception {
        var mapper = tools.jackson.databind.json.JsonMapper.builder().build();
        String envelopeJson = new String(java.util.Base64.getDecoder().decode(trialLicense), StandardCharsets.UTF_8);
        var envelope = (tools.jackson.databind.node.ObjectNode) mapper.readTree(envelopeJson);
        envelope.put("version", 1);
        envelope.put("alg", "SHA256withRSA");
        envelope.put("kid", "0".repeat(64));
        envelope.put("futureField", "ignored");
        String extended = java.util.Base64.getEncoder().encodeToString(mapper.writeValueAsBytes(envelope));

        LicenseVerifyResult result = validator.verify(extended, null);

        assertTrue(result.isSuccess(), "未知信封字段应被忽略，实际状态：" + result.getStatus() + " / " + result.getMessage());
    }

    @Test
    @DisplayName("未知信封版本必须被 API 拒绝，与 CLI 的 fail-closed 语义一致")
    void unsupportedEnvelopeVersionIsRejected() throws Exception {
        String future = withEnvelope(envelope -> envelope.put("version", 2));

        LicenseVerifyResult result = validator.verify(future, null);

        assertFalse(result.isSuccess());
        assertEquals(LicenseValidator.VerifyStatus.INVALID_FORMAT, result.getStatus());
        assertEquals("Unsupported license envelope version: 2", result.getMessage());
    }

    @Test
    @DisplayName("未知签名算法必须被 API 拒绝，与 CLI 的 fail-closed 语义一致")
    void unsupportedAlgorithmIsRejected() throws Exception {
        String badAlg = withEnvelope(envelope -> envelope.put("alg", "MD5withRSA"));

        LicenseVerifyResult result = validator.verify(badAlg, null);

        assertFalse(result.isSuccess());
        assertEquals(LicenseValidator.VerifyStatus.INVALID_FORMAT, result.getStatus());
        assertEquals("Unsupported license signature algorithm: MD5withRSA", result.getMessage());
    }

    @Test
    @DisplayName("内置 license 的 kid 与配置公钥一致，证明签名密钥未漂移")
    void licenseEnvelopeIdentifiesConfiguredKey() throws Exception {
        String configured = licenseProperties.getPublicKey();
        byte[] der = Base64.getDecoder().decode(configured);
        String expectedKid = java.util.HexFormat.of()
            .formatHex(MessageDigest.getInstance("SHA-256").digest(der));
        String envelopeJson = new String(Base64.getDecoder().decode(trialLicense), StandardCharsets.UTF_8);
        var envelope = (tools.jackson.databind.node.ObjectNode) tools.jackson.databind.json.JsonMapper.builder().build()
            .readTree(envelopeJson);

        assertEquals(1, envelope.get("version").asInt());
        assertEquals("SHA256withRSA", envelope.get("alg").asString());
        assertEquals(expectedKid, envelope.get("kid").asString());
    }
}
