package top.ruilink.inkwash.base.util;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * PageUtil clamping unit tests.
 *
 * @author Dyllon
 * @since 0.5.1
 */
class PageUtilTest {

    @Test
    @DisplayName("clampPage: 小于 1 钳制为 1")
    void clampPage_belowOne_becomesOne() {
        assertEquals(1, PageUtil.clampPage(-7));
        assertEquals(1, PageUtil.clampPage(0));
    }

    @Test
    @DisplayName("clampPage: 超过上限钳制为上限")
    void clampPage_aboveMax_capsAtMax() {
        assertEquals(PageUtil.MAX_PAGE, PageUtil.clampPage(5000, PageUtil.MAX_PAGE));
    }

    @Test
    @DisplayName("clampPage: 合法页码保持不变")
    void clampPage_withinRange_keepsValue() {
        assertEquals(42, PageUtil.clampPage(42, PageUtil.MAX_PAGE));
    }

    @Test
    @DisplayName("queryPage: 超大页码在计算 offset 前被钳制")
    void queryPage_hugePage_clampsOffsetAndMetadata() {
        AtomicLong seenOffset = new AtomicLong(-1);
        AtomicLong seenSize = new AtomicLong(-1);

        var result = PageUtil.queryPage(5000, 10, () -> 0L, (offset, size) -> {
            seenOffset.set(offset);
            seenSize.set(size);
            return List.<String>of();
        }, value -> value);

        assertEquals((long) (PageUtil.MAX_PAGE - 1) * 10, seenOffset.get());
        assertEquals(10, seenSize.get());
        assertEquals(PageUtil.MAX_PAGE, result.getPageNum());
    }
}
