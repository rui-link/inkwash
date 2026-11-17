package top.ruilink.inkwash.base.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDateTime;
import java.util.Calendar;
import java.util.GregorianCalendar;
import java.util.TimeZone;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import tools.jackson.databind.json.JsonMapper;

/**
 * Jackson 3 全局 JsonMapper 契约（评审 2026-11-17 issue #6）：
 *
 * <ul>
 * <li>配置必须真实生效：此前 {@code jackson:} 块被误放在 {@code auth:} 下，
 * {@code spring.jackson.*} 从未被读取（non-null / date-format 全部无效）。</li>
 * <li>record 的 null 字段序列化时被省略（default-property-inclusion=non-null）。</li>
 * <li>{@code java.util.Date} 输出 {@code yyyy-MM-dd HH:mm:ss}，时区 Asia/Shanghai。</li>
 * <li>{@code LocalDateTime} 保持 ISO-8601（date-format 只作用于 Date；前端 dayjs
 * 按原样解析 ISO）。</li>
 * </ul>
 */
@SpringBootTest
@DisplayName("JsonMapper 全局序列化契约")
class JacksonConfigTest {

    @Autowired
    private JsonMapper jsonMapper;

    record Sample(String name, String note) {
    }

    record Dated(java.util.Date date, LocalDateTime at) {
    }

    @Test
    @DisplayName("record 的 null 字段不参与序列化（non-null 生效）")
    void recordNullField_shouldBeOmitted() {
        String json = jsonMapper.writeValueAsString(new Sample("alice", null));

        assertFalse(json.contains("note"), () -> "null 字段应被省略，实际: " + json);
        assertTrue(json.contains("\"name\":\"alice\""));
    }

    @Test
    @DisplayName("java.util.Date 输出 yyyy-MM-dd HH:mm:ss（Asia/Shanghai）")
    void javaUtilDate_shouldUseConfiguredFormat() {
        Calendar cal = new GregorianCalendar(TimeZone.getTimeZone("Asia/Shanghai"));
        cal.clear();
        cal.set(2026, Calendar.JANUARY, 2, 3, 4, 5);
        java.util.Date date = cal.getTime();

        String json = jsonMapper.writeValueAsString(new Dated(date, null));

        assertTrue(json.contains("\"date\":\"2026-01-02 03:04:05\""), () -> "实际: " + json);
    }

    @Test
    @DisplayName("LocalDateTime 保持 ISO-8601")
    void localDateTime_shouldStayIso8601() {
        LocalDateTime at = LocalDateTime.of(2026, 1, 2, 3, 4, 5);

        String json = jsonMapper.writeValueAsString(new Sample("x", null))
            + jsonMapper.writeValueAsString(java.util.Map.of("at", at));

        assertTrue(json.contains("2026-01-02T03:04:05"), () -> "实际: " + json);
        assertEquals("alice", jsonMapper.readValue("{\"name\":\"alice\",\"unknown\":1}", Sample.class).name(),
            "未知字段应被忽略（FAIL_ON_UNKNOWN_PROPERTIES 已关闭）");
    }
}
