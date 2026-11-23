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
package top.ruilink.inkwash.base;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Guards the package-role separation documented in {@code system-design.md}
 * §2.1 (ISS-060).
 *
 * <p>
 * {@code base/handler} and {@code system/handler} used to hold three unrelated
 * roles at once: MyBatis {@code TypeHandler}s, Spring {@code Converter}s and a
 * {@code @RestControllerAdvice}. The first group is scanned package-wide by
 * {@code MybatisConfig}, so the other two made the persistence
 * config point at a namespace with mixed responsibilities.
 *
 * <p>
 * These tests read the source tree directly instead of using reflection: a
 * class that moved to the wrong package still compiles and still loads, so only
 * its declared package reveals the violation.
 */
class PackageLayoutTest {

    private static final Path MAIN_ROOT = Path.of("src", "main", "java", "top", "ruilink", "inkwash");

    @Test
    @DisplayName("handler 包内只允许出现 MyBatis TypeHandler")
    void handlerPackages_containOnlyTypeHandlers() throws IOException {
        for (String module : List.of("base", "system")) {
            Path handlerDir = MAIN_ROOT.resolve(module).resolve("handler");
            assertTrue(Files.isDirectory(handlerDir), module + "/handler 目录应存在");

            List<String> offenders = new ArrayList<>();
            for (Path file : javaFilesIn(handlerDir)) {
                String simpleName = file.getFileName().toString().replace(".java", "");
                Class<?> type = load(module, "handler", simpleName);
                if (!isTypeHandler(type)) {
                    offenders.add(module + "/handler/" + simpleName);
                }
            }
            assertTrue(offenders.isEmpty(),
                "以下类混入了 handler 包，该包应只放 MyBatis TypeHandler（见 system-design.md §2.1）：" + offenders);
        }
    }

    @Test
    @DisplayName("String→枚举的 Spring Converter 位于 convert 包，而非 handler")
    void stringToEnumConverters_liveInConvertPackages() throws IOException {
        List<String> expected = List.of("base/convert/StringToBaseStatusConverter",
            "cms/convert/StringToArticleStatusConverter", "system/convert/StringToUserStatusConverter");
        for (String fqn : expected) {
            assertTrue(Files.isRegularFile(MAIN_ROOT.resolve(fqn + ".java")), fqn + ".java 应存在");
        }
    }

    @Test
    @DisplayName("统一异常出口位于 base/advice")
    void globalExceptionHandler_livesInAdvicePackage() throws IOException {
        Path advice = MAIN_ROOT.resolve("base").resolve("advice").resolve("GlobalExceptionHandler.java");
        assertTrue(Files.isRegularFile(advice), "GlobalExceptionHandler 应位于 base/advice");

        String source = Files.readString(advice, StandardCharsets.UTF_8);
        assertTrue(source.contains("@RestControllerAdvice"), "GlobalExceptionHandler 应仍是 @RestControllerAdvice");
    }

    @Test
    @DisplayName("MyBatis type-handlers 注册只指向纯 TypeHandler 的包")
    void typeHandlersPackage_pointsAtHandlerPackagesOnly() throws IOException {
        Path config = MAIN_ROOT.resolve("base").resolve("config").resolve("MybatisConfig.java");
        assertTrue(Files.isRegularFile(config), "MybatisConfig 应位于 base/config");

        String source = Files.readString(config, StandardCharsets.UTF_8);
        int at = source.indexOf("setTypeHandlersPackage");
        assertTrue(at >= 0, "MybatisConfig 应以代码注册 type handlers 包");

        String line = source.substring(at, source.indexOf('\n', at));
        for (String pkg : line.split(",")) {
            String cleaned = pkg.replaceAll(".*setTypeHandlersPackage\\(\"|\"\\);|\"", "").trim();
            if (cleaned.isEmpty()) {
                continue;
            }
            assertTrue(cleaned.endsWith(".handler"),
                "type handlers 包不应指向非 handler 包（Web advice / Spring Converter 与持久化无关）：" + cleaned);
        }
    }

    @Test
    @DisplayName("base/util 只保留无状态纯函数工具")
    void utilPackage_containsOnlyPureFunctionUtils() throws IOException {
        Path utilDir = MAIN_ROOT.resolve("base").resolve("util");
        assertTrue(Files.isDirectory(utilDir), "base/util 目录应存在");

        List<String> pureUtils = List.of("EnumUtil.java", "PageUtil.java", "SlugUtil.java");

        List<String> actual = javaFilesIn(utilDir).stream().map(p -> p.getFileName().toString()).sorted().toList();
        List<String> offenders = actual.stream().filter(name -> !pureUtils.contains(name)).toList();

        assertTrue(offenders.isEmpty(),
            "base/util 只应保留无状态纯函数工具（PageUtil/SlugUtil/EnumUtil），以下文件应迁出：" + offenders);
        assertTrue(actual.containsAll(pureUtils), "base/util 应保留全部纯函数工具：" + pureUtils);
    }

    @Test
    @DisplayName("base/util 不得出现 Spring 装配注解")
    void utilPackage_hasNoSpringStereotypes() throws IOException {
        Path utilDir = MAIN_ROOT.resolve("base").resolve("util");
        assertTrue(Files.isDirectory(utilDir), "base/util 目录应存在");

        List<String> offenders = new ArrayList<>();
        for (Path file : javaFilesIn(utilDir)) {
            String source = Files.readString(file, StandardCharsets.UTF_8);
            if (source.contains("@Component") || source.contains("@Service")) {
                offenders.add(file.getFileName().toString());
            }
        }
        assertTrue(offenders.isEmpty(),
            "base/util 只放无状态纯函数，不得出现 @Component / @Service（见 system-design.md §2.1）：" + offenders);
    }

    @Test
    @DisplayName("base 目录重排后的目标文件均存在")
    void baseRelocation_targetFilesExist() throws IOException {
        List<String> expected = List.of("base/consts/CacheConsts", "base/consts/CharConsts",
            "base/config/DatabaseInitializer", "base/support/mask/MaskUtil", "base/support/mask/DataMaskSerializer",
            "base/support/crypto/CryptoUtil", "base/support/i18n/LocaleUtil", "base/support/sensitive/SensitiveMatcher",
            "base/web/SortValidator", "base/web/ClientInfoUtil", "base/web/ClientInfoConfig");
        for (String fqn : expected) {
            assertTrue(Files.isRegularFile(MAIN_ROOT.resolve(fqn + ".java")), fqn + ".java 应存在");
        }
    }

    private static boolean isTypeHandler(Class<?> type) {
        return org.apache.ibatis.type.BaseTypeHandler.class.isAssignableFrom(type);
    }

    private static Class<?> load(String module, String subPackage, String simpleName) {
        String fqn = "top.ruilink.inkwash." + module + "." + subPackage + "." + simpleName;
        try {
            return Class.forName(fqn, false, PackageLayoutTest.class.getClassLoader());
        } catch (ClassNotFoundException e) {
            throw new AssertionError("源码存在但类加载失败，检查包声明：" + fqn, e);
        }
    }

    private static List<Path> javaFilesIn(Path dir) throws IOException {
        try (var stream = Files.list(dir)) {
            return stream.filter(p -> p.getFileName().toString().endsWith(".java")).toList();
        }
    }
}