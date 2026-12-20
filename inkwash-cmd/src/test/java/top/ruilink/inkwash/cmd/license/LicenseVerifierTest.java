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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.List;
import java.util.function.Consumer;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * Envelope/version/type hardening of the standalone verifier (review cmd
 * L-11/L-18/L-19).
 *
 * @author Dyllon
 * @since 0.5.1
 */
@DisplayName("license 校验器：信封与载荷版本加固")
class LicenseVerifierTest {

    private static final LocalDateTime FIXED_DATE = LocalDateTime.of(2026, 1, 15, 10, 30, 0);
    private static final String MACHINE_CODE = "a1b2c3d4e5f6a7b8c9d0e1f2a3b4c5d6";

    private final LicenseKeyManager keys = new LicenseKeyManager(null, null);
    private final JsonMapper mapper = JsonMapper.builder().build();

    private LicenseData data(LicenseData.LicenseType type, int version) {
        return LicenseData.builder().subject("Inkwash").holder("Holder").email("h@example.com").issuedDate(FIXED_DATE)
            .type(type).maxUsers(10).edition("trial").modules(List.of("system")).machineCode(MACHINE_CODE)
            .version(version).build();
    }

    private String signed(LicenseData data) {
        return new LicenseGenerator(keys).generateLicense(data);
    }

    private String mutateEnvelope(String license, Consumer<ObjectNode> mutation) {
        try {
            String envelopeJson = new String(Base64.getDecoder().decode(license.trim()), StandardCharsets.UTF_8);
            ObjectNode envelope = (ObjectNode) mapper.readTree(envelopeJson);
            mutation.accept(envelope);
            return Base64.getEncoder().encodeToString(mapper.writeValueAsBytes(envelope));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    @Test
    @DisplayName("缺少 type 的载荷拒绝（L-19）")
    void missingTypeIsRejected() {
        String license = signed(data(null, 1));

        LicenseVerifier.Result result = new LicenseVerifier(keys.getPublicKey()).verify(license, MACHINE_CODE);

        assertFalse(result.valid());
        assertEquals(LicenseVerifier.Error.INVALID_TYPE, result.error());
    }

    @Test
    @DisplayName("未知内容版本拒绝（L-19）")
    void unknownContentVersionIsRejected() {
        String license = signed(data(LicenseData.LicenseType.PERMANENT, 2));

        LicenseVerifier.Result result = new LicenseVerifier(keys.getPublicKey()).verify(license, MACHINE_CODE);

        assertFalse(result.valid());
        assertEquals(LicenseVerifier.Error.UNSUPPORTED_VERSION, result.error());
    }

    @Test
    @DisplayName("没有 version/alg/kid 的旧信封仍可校验（向后兼容）")
    void legacyEnvelopeWithoutMetadataStillVerifies() {
        String license = signed(data(LicenseData.LicenseType.TRIAL, 1));

        String legacy = mutateEnvelope(license, envelope -> {
            envelope.remove("version");
            envelope.remove("alg");
            envelope.remove("kid");
        });
        LicenseVerifier.Result result = new LicenseVerifier(keys.getPublicKey()).verify(legacy, MACHINE_CODE);

        assertTrue(result.valid(), result.message());
    }

    @Test
    @DisplayName("未知信封版本拒绝")
    void unknownEnvelopeVersionIsRejected() {
        String license = signed(data(LicenseData.LicenseType.TRIAL, 1));

        String future = mutateEnvelope(license, envelope -> envelope.put("version", 2));
        LicenseVerifier.Result result = new LicenseVerifier(keys.getPublicKey()).verify(future, null);

        assertFalse(result.valid());
        assertEquals(LicenseVerifier.Error.UNSUPPORTED_VERSION, result.error());
    }

    @Test
    @DisplayName("未知签名算法拒绝")
    void unknownAlgorithmIsRejected() {
        String license = signed(data(LicenseData.LicenseType.TRIAL, 1));

        String badAlg = mutateEnvelope(license, envelope -> envelope.put("alg", "MD5withRSA"));
        LicenseVerifier.Result result = new LicenseVerifier(keys.getPublicKey()).verify(badAlg, null);

        assertFalse(result.valid());
        assertEquals(LicenseVerifier.Error.UNSUPPORTED_ALGORITHM, result.error());
    }

    @Test
    @DisplayName("信封里的未知字段被忽略（L-18）")
    void unknownEnvelopeFieldsAreIgnored() {
        String license = signed(data(LicenseData.LicenseType.TRIAL, 1));

        String extended = mutateEnvelope(license, envelope -> envelope.put("futureField", "ignored"));
        LicenseVerifier.Result result = new LicenseVerifier(keys.getPublicKey()).verify(extended, MACHINE_CODE);

        assertTrue(result.valid(), result.message());
    }

    @Test
    @DisplayName("缺机器码时返回 MACHINE_REQUIRED，供调用方按枚举决策（L-11）")
    void missingMachineCodeUsesTypedReason() {
        String license = signed(data(LicenseData.LicenseType.PERMANENT, 1));

        LicenseVerifier.Result result = new LicenseVerifier(keys.getPublicKey()).verify(license, null);

        assertFalse(result.valid());
        assertEquals(LicenseVerifier.Error.MACHINE_REQUIRED, result.error());
        assertEquals("License requires machine code binding", result.message());
    }

    @Test
    @DisplayName("已过期授权拒绝（EXPIRED）；未过期与永久授权通过")
    void expirationIsEnforced() {
        LicenseData expired = LicenseData.builder().subject("Inkwash").holder("Holder").email("h@example.com")
            .issuedDate(FIXED_DATE).expirationDate(LocalDateTime.now().minusDays(1))
            .type(LicenseData.LicenseType.TRIAL).maxUsers(10).edition("trial").modules(List.of("system"))
            .version(1).build();
        LicenseVerifier.Result expiredResult = new LicenseVerifier(keys.getPublicKey()).verify(signed(expired), null);

        assertFalse(expiredResult.valid());
        assertEquals(LicenseVerifier.Error.EXPIRED, expiredResult.error());

        LicenseData future = LicenseData.builder().subject("Inkwash").holder("Holder").email("h@example.com")
            .issuedDate(FIXED_DATE).expirationDate(LocalDateTime.now().plusDays(30))
            .type(LicenseData.LicenseType.TRIAL).maxUsers(10).edition("trial").modules(List.of("system"))
            .version(1).build();
        assertTrue(new LicenseVerifier(keys.getPublicKey()).verify(signed(future), null).valid());
        assertTrue(new LicenseVerifier(keys.getPublicKey())
            .verify(signed(data(LicenseData.LicenseType.TRIAL, 1)), MACHINE_CODE).valid(),
            "null expirationDate denotes a permanent license");
    }
}
