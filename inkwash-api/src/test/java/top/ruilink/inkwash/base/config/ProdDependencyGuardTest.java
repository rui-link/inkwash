package top.ruilink.inkwash.base.config;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 构建守卫：h2 与 h2console 只允许出现在 Maven profile（dev-deps）内，
 * 生产 JAR 不得携带内存数据库。直接扫描 pom.xml 文本——依赖坐标的位置
 * 是构建期事实，运行期反射看不出来。
 */
@DisplayName("生产依赖守卫：H2 只能在 dev-deps profile 内")
class ProdDependencyGuardTest {

    private static final Path POM = Path.of("pom.xml");

    private static String pomText() throws IOException {
        return Files.readString(POM, StandardCharsets.UTF_8);
    }

    @Test
    @DisplayName("h2 / h2console 不在主 <dependencies> 中")
    void mainDependencies_shouldNotContainH2() throws IOException {
        String pom = pomText();
        int depsEnd = pom.indexOf("</dependencies>");
        assertTrue(depsEnd > 0, "pom 应有主 dependencies 段");

        for (String artifact : new String[] { "<artifactId>h2</artifactId>",
            "<artifactId>spring-boot-h2console</artifactId>" }) {
            int at = pom.indexOf(artifact);
            if (at < 0) {
                continue; // 完全不出现也允许（未来若彻底删除依赖）
            }
            assertTrue(at > depsEnd, artifact + " 必须从主 dependencies 移到 profile 内");
        }
    }

    @Test
    @DisplayName("dev-deps profile 存在且默认激活")
    void devDepsProfile_shouldExistAndDefaultActive() throws IOException {
        String pom = pomText();
        assertTrue(pom.contains("<id>dev-deps</id>"), "应有 dev-deps profile");
        assertTrue(pom.contains("<activeByDefault>true</activeByDefault>"),
            "dev-deps 应默认激活，保证 mvn test 开箱即用");
    }
}
