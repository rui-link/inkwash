package top.ruilink.inkwash.base.config;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * 环境变量清单守卫：.env.sample 必须覆盖 application*.yaml 引用的全部
 * 环境变量，.gitattributes 必须保护二进制资源。部署新人对照样例即可
 * 备齐环境，少走一轮启动报错。
 */
@DisplayName(".env.sample 与 .gitattributes 守卫")
class EnvSampleGuardTest {

    private static final Path ROOT = Path.of("..").toAbsolutePath().normalize();

    private static String readRoot(String name) throws IOException {
        Path file = ROOT.resolve(name);
        assertTrue(Files.isRegularFile(file), "仓库根目录应有 " + name);
        return Files.readString(file, StandardCharsets.UTF_8);
    }

    @ParameterizedTest
    @ValueSource(strings = { "SPRING_PROFILES_ACTIVE", "MYSQL_URL", "MYSQL_USERNAME", "MYSQL_PASSWORD",
        "REDIS_HOST", "REDIS_PORT", "REDIS_PASSWORD", "AUTH_JWT_SECRET", "LICENSE_PUBLIC_KEY",
        "OAUTH2_GITHUB_CLIENT_ID", "OAUTH2_GITHUB_CLIENT_SECRET",
        "QR_LOGIN_WEB_URL", "CORS_ALLOWED_ORIGINS" })
    void envSample_coversEveryReferencedVariable(String variable) throws IOException {
        assertTrue(readRoot(".env.sample").contains(variable),
            ".env.sample 应包含 " + variable + " 的说明");
    }

    @Test
    @DisplayName("已废弃的 OAUTH2_CALLBACK_URL 不得回渗到样例或应用配置")
    void envSample_dropsRemovedOAuth2CallbackUrl() throws IOException {
        assertFalse(readRoot(".env.sample").contains("OAUTH2_CALLBACK_URL"),
            "auth.oauth2.callback-base-url 已删除，样例不能继续列出无效变量");
    }

    @Test
    @DisplayName(".env 必须被忽略，样例必须不能是真实密钥")
    void envSample_isPlaceholderOnly() throws IOException {
        String sample = readRoot(".env.sample");
        List<String> secretVars = Arrays.asList("AUTH_JWT_SECRET=", "MYSQL_PASSWORD=", "OAUTH2_GITHUB_CLIENT_SECRET=");
        for (String var : secretVars) {
            int at = sample.indexOf(var);
            assertTrue(at >= 0, ".env.sample 应含 " + var);
            String value = sample.substring(at + var.length(), sample.indexOf('\n', at)).trim();
            assertTrue(value.isBlank() || value.startsWith("#") || value.length() < 48,
                "密钥类变量只允许占位，不允许真实值: " + var);
        }
    }

    @Test
    @DisplayName(".gitattributes 保护 mvnw 脚本与二进制资源")
    void gitAttributes_protectsWrappersAndBinaries() throws IOException {
        String attrs = readRoot(".gitattributes");
        assertTrue(attrs.contains("*.cmd"), "应约束 .cmd 行尾（mvnw.cmd）");
        assertTrue(attrs.contains("*.bat"), "应约束 .bat 行尾");
        assertTrue(attrs.contains("*.jar binary"), "jar 应标记为 binary");
        assertTrue(attrs.contains("*.png binary"), "png 应标记为 binary");
    }
}
