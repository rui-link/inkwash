package top.ruilink.inkwash.security.ratelimit;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 认证面限流核心逻辑。
 */
@DisplayName("RateLimiterService 令牌耗尽语义")
class RateLimiterServiceTest {

    private final RateLimiterService service = new RateLimiterService();

    @Test
    @DisplayName("10 次/分钟：第 11 次被拒绝，独立 key 互不影响")
    void tryConsume_exhaustsBucketPerKey() {
        String key = "rl:login-ip:1.2.3.4";

        for (int i = 0; i < 10; i++) {
            final int attempt = i;
            assertTrue(service.tryConsume(key, 10, 60), () -> "第 " + (attempt + 1) + " 次应通过");
        }
        assertFalse(service.tryConsume(key, 10, 60), "第 11 次应被拒绝");
        assertTrue(service.tryConsume("rl:login-ip:5.6.7.8", 10, 60), "不同 IP 的桶相互独立");
    }

    @Test
    @DisplayName("并发 tryConsume 不超发")
    void tryConsume_isThreadSafe() throws Exception {
        String key = "rl:login-ip:concurrent";
        int threads = 20;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch latch = new CountDownLatch(1);
        List<Future<Boolean>> results = new ArrayList<>();

        for (int i = 0; i < threads; i++) {
            results.add(pool.submit(() -> {
                latch.await();
                return service.tryConsume(key, 10, 60);
            }));
        }
        latch.countDown();

        long granted = results.stream().filter(f -> {
            try {
                return f.get();
            } catch (Exception e) {
                return false;
            }
        }).count();
        pool.shutdownNow();

        assertTrue(granted <= 10, () -> "并发下最多发放 10 个令牌，实际 " + granted);
    }

    @Test
    @DisplayName("高基数 key 下桶数量保持有界，不再无限增长")
    void tryConsume_bucketsStayBounded() {
        for (int i = 0; i < 10_050; i++) {
            service.tryConsume("rl:probe:" + i, 10, 60);
        }

        assertTrue(service.liveBucketCount() <= 10_000,
            () -> "桶数量应受上限约束，实际 " + service.liveBucketCount());
    }
}
