package top.ruilink.inkwash.base.config;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 日志配置守卫：logback-spring.xml 必须提供 prod 滚动文件、traceId、
 * 异步落盘；这些是运维事故排查时的生存需求，文本扫描即可验证，
 * 无需真的滚动日志。
 */
@DisplayName("logback-spring.xml 生产日志守卫")
class LogbackConfigGuardTest {

    private static final Path XML = Path.of("src", "main", "resources", "logback-spring.xml");

    private static String xml() throws IOException {
        assertTrue(Files.isRegularFile(XML), "logback-spring.xml 应存在于 main/resources");
        return Files.readString(XML, StandardCharsets.UTF_8);
    }

    @Test
    @DisplayName("prod 段包含滚动文件策略 10MB/15天/150MB")
    void prodProfile_hasRollingPolicy() throws IOException {
        String source = xml();
        assertTrue(source.contains("SizeAndTimeBasedRollingPolicy"), "应使用 SizeAndTimeBasedRollingPolicy");
        assertTrue(source.contains("<maxFileSize>10MB</maxFileSize>"), "单文件上限 10MB");
        assertTrue(source.contains("<maxHistory>15</maxHistory>"), "保留 15 天");
        assertTrue(source.contains("<totalSizeCap>150MB</totalSizeCap>"), "总量上限 150MB");
    }

    @Test
    @DisplayName("prod 文件 pattern 携带 traceId")
    void prodPattern_carriesTraceId() throws IOException {
        assertTrue(xml().contains("[%X{traceId:-}]"), "pattern 应包含 [%X{traceId:-}]");
    }

    @Test
    @DisplayName("prod 使用 AsyncAppender 且不丢弃日志")
    void prodUsesAsyncAppender_withoutDiscarding() throws IOException {
        String source = xml();
        assertTrue(source.contains("ch.qos.logback.classic.AsyncAppender"), "文件输出应异步化");
        assertTrue(source.contains("<queueSize>1024</queueSize>"), "队列 1024");
        assertTrue(source.contains("<discardingThreshold>0</discardingThreshold>"), "discardingThreshold=0 不丢日志");
    }

    @Test
    @DisplayName("非 prod 仍走 Boot 默认控制台，dev 行为不变")
    void devKeepsBootConsoleDefaults() throws IOException {
        String source = xml();
        assertTrue(source.contains("<springProfile name=\"!prod\">"), "应有 !prod 段");
        assertTrue(source.contains("console-appender.xml"), "dev 应包含 Boot 默认控制台");
    }
}
