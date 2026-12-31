package top.ruilink.inkwash.security.license;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.ResourceBundleMessageSource;

import tools.jackson.databind.json.JsonMapper;

import top.ruilink.inkwash.base.support.i18n.LocaleUtil;

/**
 * License warning message mapping and configured license loading unit tests.
 *
 * @author Dyllon
 * @since 0.5.1
 */
class LicenseValidatorTest {

    /**
     * Warning 文案已改为 i18n：用真实 MessageSource 验证
     * key 能解析到语言包，而不是断言硬编码中文。
     */
    static {
        var source = new ResourceBundleMessageSource();
        source.setBasename("i18n/messages");
        source.setDefaultEncoding("UTF-8");
        new LocaleUtil(source);
    }

    @Test
    @DisplayName("warning消息映射 - 未授权（i18n key 解析）")
    void getWarningMessage_NoLicense() {
        assertEquals("管理系统未授权使用，请联系管理员获取有效License", LicenseValidator.getWarningMessage("NO_LICENSE", ""));
    }

    @Test
    @DisplayName("warning消息映射 - 签名无效（i18n key 解析）")
    void getWarningMessage_InvalidSignature() {
        assertEquals("License验证失败，License可能已被篡改", LicenseValidator.getWarningMessage("INVALID_SIGNATURE", ""));
    }

    @Test
    @DisplayName("warning消息映射 - 默认分支（i18n key + 占位符）")
    void getWarningMessage_Default() {
        assertEquals("License验证失败: boom", LicenseValidator.getWarningMessage("ERROR", "boom"));
    }

    /**
     * The repository ships a TRIAL licence so that a fresh clone runs the complete
     * system with no manual step.
     */
    @Test
    @DisplayName("随包附带试用授权，clone 后无需任何手工步骤即可读取")
    void getConfiguredLicense_readsBundledTrialLicense() {
        LicenseValidator validator = new LicenseValidator(new LicenseProperties());

        String license = validator.getConfiguredLicense();

        assertNotNull(license, "仓库应随包附带试用授权，让新用户开箱即可体验完整功能");
        assertFalse(license.isBlank(), "随包授权内容不应为空");
    }

    /**
     * The bundled trial must stay on the trial tier. Without this, editing the
     * shipped file to raise {@code maxUsers} would be the only way to detect a
     * tampered bundle, and a widened trial would silently pass every other test
     * here.
     */
    @Test
    @DisplayName("随包授权是已签名的试用档，不携带商业档位的权益")
    void getConfiguredLicense_isSignedTrialTierOnly() {
        LicenseValidator validator = new LicenseValidator(new LicenseProperties());

        String license = validator.getConfiguredLicense();
        String json = new String(Base64.getDecoder().decode(license.trim()),
            StandardCharsets.UTF_8);

        assertTrue(json.contains("\"signature\""), "随包授权应为已签名的 license 文件");
        // The payload is signed rather than edited in place, so the trial tier is
        // asserted on
        // the decoded content. Signature verification itself needs the configured
        // public key
        // and is covered by TrialLicenseVerificationSpec, which wires the real config.
        String payload = new String(
            Base64.getDecoder()
                .decode(new JsonMapper().readTree(json).get("content").asString()),
            StandardCharsets.UTF_8);

        assertTrue(payload.contains("\"type\":\"TRIAL\""), "随包授权必须是 TRIAL —— 商业档位只通过外部配置路径下发");
        assertTrue(payload.contains("\"machineCode\":null"), "随包授权的 machineCode 应为 null：预签名的文件无法绑定到 clone 者的机器");
    }

    @Test
    @DisplayName("到期日期强制校验：过期返回 EXPIRED，未过期与永久授权通过")
    void verify_enforcesExpirationDate() throws Exception {
        KeyPairGenerator keyGen = KeyPairGenerator.getInstance("RSA");
        keyGen.initialize(2048);
        KeyPair keys = keyGen.generateKeyPair();
        LicenseProperties props = new LicenseProperties();
        props.setPublicKey(Base64.getEncoder().encodeToString(keys.getPublic().getEncoded()));
        LicenseValidator validator = new LicenseValidator(props);
        validator.init();

        LicenseValidator.LicenseVerifyResult expired = validator.verify(signed(licenseData(
            LocalDateTime.now().minusMinutes(1)), keys), null);
        assertFalse(expired.isSuccess());
        assertEquals(LicenseValidator.VerifyStatus.EXPIRED, expired.getStatus());
        assertEquals("License已过期，请联系管理员获取有效License",
            LicenseValidator.getWarningMessage(expired.getStatus().name(), expired.getMessage()));

        assertTrue(validator.verify(signed(licenseData(LocalDateTime.now().plusDays(1)), keys), null).isSuccess());
        assertTrue(validator.verify(signed(licenseData(null), keys), null).isSuccess(),
            "expirationDate 为 null 表示永久授权");
    }

    private static LicenseData licenseData(LocalDateTime expirationDate) {
        return new LicenseData("Inkwash", "Holder", "h@example.com", LocalDateTime.now().minusDays(1),
            expirationDate, null, LicenseData.LicenseType.TRIAL, 10, "trial", null, List.of("system"), 1);
    }

    private static String signed(LicenseData data, KeyPair keys) throws Exception {
        var mapper = JsonMapper.builder().build();
        String contentBase64 = Base64.getEncoder()
            .encodeToString(mapper.writeValueAsString(data).getBytes(StandardCharsets.UTF_8));
        Signature signer = Signature.getInstance("SHA256withRSA");
        signer.initSign(keys.getPrivate());
        signer.update(contentBase64.getBytes(StandardCharsets.UTF_8));
        String signature = Base64.getEncoder().encodeToString(signer.sign());
        String envelope = mapper.writeValueAsString(Map.of("version", 1, "alg", "SHA256withRSA", "kid", "test",
            "content", contentBase64, "signature", signature));
        return Base64.getEncoder().encodeToString(envelope.getBytes(StandardCharsets.UTF_8));
    }
}
