package top.ruilink.inkwash.base.util;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 公共接口分页参数钳制助手的单元测试。
 *
 * @author Dyllon
 * @since 0.5.1
 */
@DisplayName("PageUtil 公共分页钳制")
class PageUtilClampTest {

    @Test
    @DisplayName("clampPage: 0 → 1")
    void clampPage_zero_becomes_one() {
        assertEquals(1, PageUtil.clampPage(0));
    }

    @Test
    @DisplayName("clampPage: 负数 → 1")
    void clampPage_negative_becomes_one() {
        assertEquals(1, PageUtil.clampPage(-5));
    }

    @Test
    @DisplayName("clampPage: 正常值保持不变")
    void clampPage_positive_kept() {
        assertEquals(3, PageUtil.clampPage(3));
    }

    @Test
    @DisplayName("clampSize: 超顶被钳到 max")
    void clampSize_overshoots_capped_at_max() {
        assertEquals(100, PageUtil.clampSize(100000, 100));
    }

    @Test
    @DisplayName("clampSize: 0 与负数 → 1")
    void clampSize_nonPositive_becomes_one() {
        assertEquals(1, PageUtil.clampSize(0, 100));
        assertEquals(1, PageUtil.clampSize(-3, 100));
    }

    @Test
    @DisplayName("clampSize: 正常范围保持不变")
    void clampSize_within_passes_through() {
        assertEquals(20, PageUtil.clampSize(20, 100));
    }
}
