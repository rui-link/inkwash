package top.ruilink.inkwash.base.service.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static top.ruilink.inkwash.base.consts.CacheConsts.GENERAL_CACHE;
import static top.ruilink.inkwash.base.consts.CacheConsts.GENERAL_TTL_CACHE;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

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
        cacheManager.registerCustomCache(GENERAL_CACHE, Caffeine.newBuilder().maximumSize(10000).recordStats().build());
        cacheManager.registerCustomCache(GENERAL_TTL_CACHE, Caffeine.newBuilder().maximumSize(10000).recordStats().build());
        service = new CaffeineCacheServiceImpl(cacheManager);
    }

    @Test
    void containsKey_OnPlainCache_WhenPresent_ReturnsTrue() {
        cacheManager.getCache(GENERAL_CACHE).put("plain-key", "value");

        assertTrue(service.containsKey("plain-key"));
    }

    @Test
    void containsKey_OnTtlCache_WhenPresent_ReturnsTrue() {
        service.putEntry("ttl-key", "value", Duration.ofMinutes(1));

        assertTrue(service.containsKey("ttl-key"));
    }

    @Test
    void containsKey_WhenAbsent_ReturnsFalse() {
        assertFalse(service.containsKey("missing-key"));
    }

    @Test
    void containsKey_ChecksWithoutMutatingOrCreatingEntries() {
        service.putEntry("ttl-key", "value", Duration.ofMinutes(1));

        assertTrue(service.containsKey("ttl-key"));
        assertFalse(service.containsKey("missing-key"));
        assertEquals(0, nativeCacheSize(GENERAL_CACHE));
        assertEquals(1, nativeCacheSize(GENERAL_TTL_CACHE));
        assertEquals("value", service.getEntry("ttl-key", String.class));
    }

    @Test
    void putIfAbsent_WhenAbsent_InsertsAndReturnsTrue() {
        assertTrue(service.putIfAbsent("cas-key", "first", Duration.ofMinutes(1)));

        assertTrue(service.containsKey("cas-key"));
        assertEquals("first", service.getEntry("cas-key", String.class));
    }

    @Test
    void putIfAbsent_WhenPresent_DoesNotOverwriteAndReturnsFalse() {
        assertTrue(service.putIfAbsent("cas-key", "first", Duration.ofMinutes(1)));

        assertFalse(service.putIfAbsent("cas-key", "second", Duration.ofMinutes(1)));

        assertEquals("first", service.getEntry("cas-key", String.class));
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
    void setTtl_OwnsEvictionRegardlessOfWhichCacheHoldsTheKey() throws Exception {
        // Counter-style keys live in the non-TTL general cache; setTtl() must still
        // schedule their eviction so attacker-supplied counters cannot live forever.
        service.incrementAndGet("counter-key", 1L);
        assertNull(service.deadlineOf("counter-key"));

        service.setTtl("counter-key", Duration.ofMillis(300));
        assertNotNull(service.deadlineOf("counter-key"));

        Thread.sleep(700);

        assertFalse(service.containsKey("counter-key"));
        assertNull(service.getEntry("counter-key", Object.class));
    }

    @Test
    void setTtl_NoDeadlineWithoutCall() throws Exception {
        cacheManager.getCache(GENERAL_CACHE).put("plain-key", "value");
        Thread.sleep(200);
        assertTrue(service.containsKey("plain-key"));
        assertNull(service.deadlineOf("plain-key"));
    }

    @Test
    void putWithTtl_valueExpiresAfterTtl() throws Exception {
        service.putEntry("expiring-key", "value", Duration.ofMillis(200));

        assertTrue(service.containsKey("expiring-key"));
        assertEquals("value", service.getEntry("expiring-key", String.class));

        Thread.sleep(700);

        assertFalse(service.containsKey("expiring-key"));
        assertNull(service.getEntry("expiring-key", Object.class));
    }

    @Test
    void putWithTtl_physicallyEvictsEntryAfterTtl() throws Exception {
        service.putEntry("expiring-key", "value", Duration.ofMillis(200));

        awaitSize(GENERAL_TTL_CACHE, 1, 1000);
        awaitSize(GENERAL_TTL_CACHE, 0, 3000);
    }

    @Test
    void putWithNullTtl_appliesCacheWideDefaultTtl() {
        service.putEntry("default-key", "value", null);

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
        service.putEntry("key", "value", Duration.ofMillis(100));
        service.putEntry("key", "value2", Duration.ofMinutes(5));

        Thread.sleep(400);

        assertTrue(service.containsKey("key"));
        assertEquals("value2", service.getEntry("key", String.class));
    }

    @Test
    void incrementAndGet_accumulatesAcrossCalls() {
        service.incrementAndGet("counter", 2L);
        service.incrementAndGet("counter", 3L);

        assertEquals(5L, service.getLongValue("counter"));
    }

    @Test
    void incrementAndGet_addsToExistingIntegerValue() {
        service.incrementAndGet("counter", 7);

        service.incrementAndGet("counter", 5L);

        assertEquals(12L, service.getLongValue("counter"));
    }

    @Test
    void incrementAndGet_replacesNonNumericValue() {
        cacheManager.getCache(GENERAL_CACHE).put("counter", "not-a-number");

        service.incrementAndGet("counter", 4L);

        assertEquals(4L, service.getLongValue("counter"));
    }

    @Test
    @DisplayName("50 线程并发 addSetMember 同一 key：getSetMembers 不丢任何成员")
    void addSetMember_concurrentWrites_allMembersSurvive() throws Exception {
        String key = "jwt:user-fams:42";
        int threads = 50;
        var pool = Executors.newFixedThreadPool(threads);
        var latch = new CountDownLatch(1);
        var futures = new ArrayList<Future<?>>();

        for (int i = 0; i < threads; i++) {
            final String member = "fam-" + i;
            futures.add(pool.submit(() -> {
                try {
                    latch.await();
                    service.addSetMember(key, member, Duration.ofMinutes(10));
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

        var members = service.getSetMembers(key);
        assertEquals(threads, members.size(), () -> "并发 addSetMember 不应丢成员，实际: " + members);
        for (int i = 0; i < threads; i++) {
            assertTrue(members.contains("fam-" + i));
        }
    }

    @Test
    @DisplayName("getSetMembers 返回快照，修改返回值不影响缓存")
    void getSetMembers_returnsDetachedSnapshot() {
        String key = "jwt:active-jti:7";
        service.addSetMember(key, "jti-1", Duration.ofMinutes(5));

        var members = service.getSetMembers(key);
        members.add("pollution");

        assertFalse(service.getSetMembers(key).contains("pollution"));
    }

    @Test
    @DisplayName("getAndRemove 原子取出并删除，第二次调用拿不到")
    void getAndRemove_claimsValueOnce() {
        service.putEntry("ticket-key", "ticket-value", Duration.ofMinutes(1));

        assertEquals("ticket-value", service.getAndRemove("ticket-key", String.class));
        assertFalse(service.containsKey("ticket-key"));
        assertNull(service.getAndRemove("ticket-key", String.class));
    }

    @Test
    @DisplayName("50 线程并发 getAndRemove 同一 key：只有一个线程拿到值")
    void getAndRemove_concurrentClaim_onlyOneWinner() throws Exception {
        int threads = 50;
        service.putEntry("ticket-key", "single-use", Duration.ofMinutes(1));
        var pool = Executors.newFixedThreadPool(threads);
        var latch = new CountDownLatch(1);
        var winners = new AtomicInteger();
        var futures = new ArrayList<Future<?>>();

        for (int i = 0; i < threads; i++) {
            futures.add(pool.submit(() -> {
                try {
                    latch.await();
                    if (service.getAndRemove("ticket-key", String.class) != null) {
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