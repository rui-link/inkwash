package top.ruilink.inkwash.base.service.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.cache.caffeine.CaffeineCacheManager;

import com.github.benmanes.caffeine.cache.Caffeine;

/**
 * Caffeine cache service expiry and lookup unit tests.
 *
 * @author Dyllon
 * @since 0.5.1
 */
class CaffeineCacheServiceImplTest {

    private CaffeineCacheManager cacheManager;
    private CaffeineCacheServiceImpl service;

    @BeforeEach
    void setUp() {
        cacheManager = new CaffeineCacheManager();
        cacheManager.registerCustomCache("general", Caffeine.newBuilder().maximumSize(10000).recordStats().build());
        cacheManager.registerCustomCache("generalTtl", Caffeine.newBuilder().maximumSize(10000).recordStats().build());
        service = new CaffeineCacheServiceImpl(cacheManager);
    }

    @Test
    void hasKey_OnPlainCache_WhenPresent_ReturnsTrue() {
        service.put("plain-key", "value");

        assertTrue(service.hasKey("plain-key"));
    }

    @Test
    void hasKey_OnTtlCache_WhenPresent_ReturnsTrue() {
        service.put("ttl-key", "value", Duration.ofMinutes(1));

        assertTrue(service.hasKey("ttl-key"));
    }

    @Test
    void hasKey_WhenAbsent_ReturnsFalse() {
        assertFalse(service.hasKey("missing-key"));
    }

    @Test
    void hasKey_ChecksWithoutMutatingOrCreatingEntries() {
        service.put("ttl-key", "value", Duration.ofMinutes(1));

        assertTrue(service.hasKey("ttl-key"));
        assertFalse(service.hasKey("missing-key"));
        assertEquals(0, nativeCacheSize("general"));
        assertEquals(1, nativeCacheSize("generalTtl"));
        assertEquals("value", service.get("ttl-key"));
    }

    @Test
    void putIfAbsent_WhenAbsent_InsertsAndReturnsTrue() {
        assertTrue(service.putIfAbsent("cas-key", "first", Duration.ofMinutes(1)));

        assertTrue(service.hasKey("cas-key"));
        assertEquals("first", service.get("cas-key"));
    }

    @Test
    void putIfAbsent_WhenPresent_DoesNotOverwriteAndReturnsFalse() {
        assertTrue(service.putIfAbsent("cas-key", "first", Duration.ofMinutes(1)));

        assertFalse(service.putIfAbsent("cas-key", "second", Duration.ofMinutes(1)));

        assertEquals("first", service.get("cas-key"));
    }

    @Test
    void putIfAbsent_LoserDoesNotExtendWinnerDeadline() throws Exception {
        // First write owns the entry; the loser must not reschedule/extend its TTL,
        // otherwise replay detection windows can be prolonged indefinitely.
        assertTrue(service.putIfAbsent("cas-key", "first", Duration.ofMillis(300)));
        Instant winnerDeadline = service.deadlineOf("cas-key");

        assertFalse(service.putIfAbsent("cas-key", "second", Duration.ofMinutes(5)));

        assertEquals(winnerDeadline, service.deadlineOf("cas-key"));
    }

    @Test
    void expire_OwnsEvictionRegardlessOfWhichCacheHoldsTheKey() throws Exception {
        // Counter-style keys live in the non-TTL general cache; expire() must still
        // schedule their eviction so attacker-supplied counters cannot live forever.
        service.put("counter-key", 1L);
        assertNull(service.deadlineOf("counter-key"));

        service.expire("counter-key", Duration.ofMillis(300));
        assertNotNull(service.deadlineOf("counter-key"));

        Thread.sleep(700);

        assertFalse(service.hasKey("counter-key"));
        assertNull(service.get("counter-key"));
    }

    @Test
    void expire_NoDeadlineWithoutCall() throws Exception {
        service.put("plain-key", "value");
        Thread.sleep(200);
        assertTrue(service.hasKey("plain-key"));
        assertNull(service.deadlineOf("plain-key"));
    }

    @Test
    void putWithTtl_valueExpiresAfterTtl() throws Exception {
        service.put("expiring-key", "value", Duration.ofMillis(200));

        assertTrue(service.hasKey("expiring-key"));
        assertEquals("value", service.get("expiring-key"));

        Thread.sleep(700);

        assertFalse(service.hasKey("expiring-key"));
        assertNull(service.get("expiring-key"));
    }

    @Test
    void putWithTtl_physicallyEvictsEntryAfterTtl() throws Exception {
        service.put("expiring-key", "value", Duration.ofMillis(200));

        awaitSize("generalTtl", 1, 1000);
        awaitSize("generalTtl", 0, 3000);
    }

    @Test
    void putWithoutTtl_usesGeneralCacheWideDefault() throws Exception {
        service.put("plain-key", "value");

        Thread.sleep(300);

        assertTrue(service.hasKey("plain-key"));
        assertEquals("value", service.get("plain-key"));
        assertEquals(1, nativeCacheSize("general"));
        assertEquals(0, nativeCacheSize("generalTtl"));
    }

    @Test
    void putWithNullTtl_appliesCacheWideDefaultTtl() {
        service.put("default-key", "value", null);

        Instant deadline = service.deadlineOf("default-key");
        assertNotNull(deadline);
        long remainingMs = Duration.between(Instant.now(), deadline).toMillis();
        assertTrue(remainingMs <= CaffeineCacheServiceImpl.DEFAULT_TTL.toMillis(),
            "remaining " + remainingMs + "ms must not exceed cache default");
        assertTrue(remainingMs > CaffeineCacheServiceImpl.DEFAULT_TTL.toMillis() - 1000,
            "remaining " + remainingMs + "ms must stay close to cache default");
    }

    @Test
    void putWithLongerTtl_supersedesEarlierShorterTtl() throws Exception {
        service.put("key", "value", Duration.ofMillis(100));
        service.put("key", "value2", Duration.ofMinutes(5));

        Thread.sleep(400);

        assertTrue(service.hasKey("key"));
        assertEquals("value2", service.get("key"));
    }

    @Test
    void increment_accumulatesAcrossCalls() {
        service.increment("counter", 2L);
        service.increment("counter", 3L);

        assertEquals(5L, service.getIncrement("counter"));
    }

    @Test
    void increment_addsToExistingIntegerValue() {
        service.put("counter", 7);

        service.increment("counter", 5L);

        assertEquals(12L, service.getIncrement("counter"));
    }

    @Test
    void increment_replacesNonNumericValue() {
        service.put("counter", "not-a-number");

        service.increment("counter", 4L);

        assertEquals(4L, service.getIncrement("counter"));
    }

    @Test
    @DisplayName("50 线程并发 sAdd 同一 key：sMembers 不丢任何成员")
    void sAdd_concurrentWrites_allMembersSurvive() throws Exception {
        String key = "jwt:user-fams:42";
        int threads = 50;
        var pool = java.util.concurrent.Executors.newFixedThreadPool(threads);
        var latch = new java.util.concurrent.CountDownLatch(1);
        var futures = new java.util.ArrayList<java.util.concurrent.Future<?>>();

        for (int i = 0; i < threads; i++) {
            final String member = "fam-" + i;
            futures.add(pool.submit(() -> {
                try {
                    latch.await();
                    service.sAdd(key, member, Duration.ofMinutes(10));
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }));
        }
        latch.countDown();
        for (var future : futures) {
            future.get();
        }
        pool.shutdownNow();

        var members = service.sMembers(key);
        assertEquals(threads, members.size(), () -> "并发 sAdd 不应丢成员，实际: " + members);
        for (int i = 0; i < threads; i++) {
            assertTrue(members.contains("fam-" + i));
        }
    }

    @Test
    @DisplayName("sMembers 返回快照，修改返回值不影响缓存")
    void sMembers_returnsDetachedSnapshot() {
        String key = "jwt:active-jti:7";
        service.sAdd(key, "jti-1", Duration.ofMinutes(5));

        var members = service.sMembers(key);
        members.add("pollution");

        assertFalse(service.sMembers(key).contains("pollution"));
    }

    @Test
    @DisplayName("getAndDelete 原子取出并删除，第二次调用拿不到")
    void getAndDelete_claimsValueOnce() {
        service.put("ticket-key", "ticket-value", Duration.ofMinutes(1));

        assertEquals("ticket-value", service.getAndDelete("ticket-key", String.class));
        assertFalse(service.hasKey("ticket-key"));
        assertNull(service.getAndDelete("ticket-key", String.class));
    }

    @Test
    @DisplayName("50 线程并发 getAndDelete 同一 key：只有一个线程拿到值")
    void getAndDelete_concurrentClaim_onlyOneWinner() throws Exception {
        int threads = 50;
        service.put("ticket-key", "single-use", Duration.ofMinutes(1));
        var pool = java.util.concurrent.Executors.newFixedThreadPool(threads);
        var latch = new java.util.concurrent.CountDownLatch(1);
        var winners = new java.util.concurrent.atomic.AtomicInteger();
        var futures = new java.util.ArrayList<java.util.concurrent.Future<?>>();

        for (int i = 0; i < threads; i++) {
            futures.add(pool.submit(() -> {
                try {
                    latch.await();
                    if (service.getAndDelete("ticket-key", String.class) != null) {
                        winners.incrementAndGet();
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }));
        }
        latch.countDown();
        for (var future : futures) {
            future.get();
        }
        pool.shutdownNow();

        assertEquals(1, winners.get(), "一次性票据只能被兑换一次");
    }

    private void awaitSize(String cacheName, long expected, long timeoutMillis) throws InterruptedException {
        long deadline = System.currentTimeMillis() + timeoutMillis;
        while (nativeCacheSize(cacheName) != expected && System.currentTimeMillis() < deadline) {
            Thread.sleep(20);
        }
        assertEquals(expected, nativeCacheSize(cacheName));
    }

    private long nativeCacheSize(String cacheName) {
        com.github.benmanes.caffeine.cache.Cache<?, ?> cache = (com.github.benmanes.caffeine.cache.Cache<?, ?>) cacheManager
            .getCache(cacheName).getNativeCache();
        return cache.estimatedSize();
    }
}