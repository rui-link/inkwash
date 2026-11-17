package top.ruilink.inkwash.security.jwt;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 启动期 JWT 密钥校验（评审 2026-11-17 M1 / DR-S5）。
 *
 * <p>生产 profile 不得回退到公开的 dev 密钥：dev 默认值必须进入黑名单，
 * 未解析的 {@code ${...}} 占位符必须被拒绝（fail closed）。</p>
 */
@DisplayName("JwtTokenConfig 启动期密钥校验")
class JwtTokenConfigTest {

    /** application-dev.yaml 曾经内置、三处 yaml 曾默认回退的公开 dev 密钥。 */
    private static final String PUBLIC_DEV_SECRET = "inkwash-dev-jwt-secret-key-for-development-only-2026!!";

    private JwtTokenConfig configWithSecret(String secret) {
        JwtTokenConfig config = new JwtTokenConfig();
        config.setSecret(secret);
        return config;
    }

    @Test
    @DisplayName("公开的 dev 默认密钥必须被黑名单拒绝")
    void validate_whenSecretIsPublicDevValue_shouldThrow() {
        JwtTokenConfig config = configWithSecret(PUBLIC_DEV_SECRET);

        IllegalStateException ex = assertThrows(IllegalStateException.class, config::validate);
        assertTrue(ex.getMessage().contains("publicly known"),
            () -> "应提示公开示例值，实际: " + ex.getMessage());
    }

    @Test
    @DisplayName("未解析的 ${...} 占位符应被视为密钥缺失")
    void validate_whenSecretIsUnresolvedPlaceholder_shouldThrow() {
        JwtTokenConfig config = configWithSecret("${AUTH_JWT_SECRET}");

        assertThrows(IllegalStateException.class, config::validate);
    }

    @Test
    @DisplayName("密钥缺失（null/空白）应拒绝启动")
    void validate_whenSecretMissing_shouldThrow() {
        assertThrows(IllegalStateException.class, () -> configWithSecret(null).validate());
        assertThrows(IllegalStateException.class, () -> configWithSecret("   ").validate());
    }

    @Test
    @DisplayName("密钥短于 48 字节应拒绝启动")
    void validate_whenSecretTooShort_shouldThrow() {
        JwtTokenConfig config = configWithSecret("a".repeat(47));

        IllegalStateException ex = assertThrows(IllegalStateException.class, config::validate);
        assertTrue(ex.getMessage().contains("too short"), () -> "应提示过短，实际: " + ex.getMessage());
    }

    @Test
    @DisplayName("合法的 48+ 字节随机密钥应通过校验")
    void validate_whenSecretIsValid_shouldPass() {
        JwtTokenConfig config = configWithSecret("x".repeat(48));

        assertDoesNotThrow(config::validate);
    }
}
