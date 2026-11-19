package top.ruilink.inkwash.base.service;

import java.time.Duration;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/**
 * In-memory {@link CacheService} for tests, with the same TTL and atomicity
 * semantics as the Caffeine and Redis back-ends.
 *
 * <p>
 * Tests that need to prove cross-instance behaviour construct two services over
 * one shared instance and check that state written by one is visible to the
 * other.
 * </p>
 *
 * @author Dyllon
 * @since 0.5.1
 */
public final class InMemoryCacheService implements CacheService {

    private record Entry(Object value, long deadlineNanos) {

        boolean isExpired(long nowNanos) {
            return deadlineNanos >= 0 && nowNanos >= deadlineNanos;
        }
    }

    private final ConcurrentMap<String, Entry> store = new ConcurrentHashMap<>();

    private final ConcurrentMap<String, Duration> expiries = new ConcurrentHashMap<>();

    private static long deadlineOf(Duration ttl) {
        return ttl == null || ttl.isZero() || ttl.isNegative() ? -1L : System.nanoTime() + ttl.toNanos();
    }

    private Entry liveEntry(String key) {
        Entry entry = store.get(key);
        if (entry != null && entry.isExpired(System.nanoTime())) {
            store.remove(key, entry);
            return null;
        }
        return entry;
    }

    @Override
    public void put(String key, Object value, Duration ttl) {
        expiries.put(key, ttl);
        store.put(key, new Entry(value, deadlineOf(ttl)));
    }

    @Override
    public boolean putIfAbsent(String key, Object value, Duration ttl) {
        boolean inserted = store.putIfAbsent(key, new Entry(value, deadlineOf(ttl))) == null;
        if (inserted) {
            expiries.put(key, ttl);
        }
        return inserted;
    }

    @Override
    public void put(String key, Object value) {
        store.put(key, new Entry(value, -1L));
    }

    @Override
    public <T> T get(String key, Class<T> type) {
        Entry entry = liveEntry(key);
        return entry != null && type.isInstance(entry.value()) ? type.cast(entry.value()) : null;
    }

    @Override
    public Object get(String key) {
        Entry entry = liveEntry(key);
        return entry == null ? null : entry.value();
    }

    @Override
    public void evict(String key) {
        store.remove(key);
    }

    @Override
    public <T> T getAndDelete(String key, Class<T> type) {
        Entry removed = store.remove(key);
        if (removed == null || removed.isExpired(System.nanoTime())) {
            return null;
        }
        return type.isInstance(removed.value()) ? type.cast(removed.value()) : null;
    }

    @Override
    public boolean hasKey(String key) {
        return liveEntry(key) != null;
    }

    @Override
    public void increment(String key, long delta) {
        store.compute(key, (_, existing) -> {
            Entry current = existing != null && existing.isExpired(System.nanoTime()) ? null : existing;
            long value = current != null && current.value() instanceof Number number ? number.longValue() : 0L;
            long deadline = current == null ? -1L : current.deadlineNanos();
            return new Entry(value + delta, deadline);
        });
    }

    @Override
    public boolean expire(String key, Duration ttl) {
        expiries.put(key, ttl);
        store.computeIfPresent(key, (_, entry) -> new Entry(entry.value(), deadlineOf(ttl)));
        return true;
    }

    @Override
    public Long getIncrement(String key) {
        Entry entry = liveEntry(key);
        return entry != null && entry.value() instanceof Number number ? number.longValue() : null;
    }

    @Override
    public void sAdd(String key, String value, Duration ttl) {
        store.compute(key, (_, existing) -> {
            Set<String> members = new LinkedHashSet<>();
            if (existing != null && existing.value() instanceof Set<?> current) {
                current.forEach(member -> members.add(String.valueOf(member)));
            }
            members.add(value);
            return new Entry(members, deadlineOf(ttl));
        });
    }

    @Override
    public Set<String> sMembers(String key) {
        Entry entry = liveEntry(key);
        if (entry == null || !(entry.value() instanceof Set<?> members)) {
            return Set.of();
        }
        Set<String> snapshot = new LinkedHashSet<>();
        members.forEach(member -> snapshot.add(String.valueOf(member)));
        return snapshot;
    }

    /**
     * Returns the last TTL armed for {@code key}, for assertions.
     */
    public Duration expiryOf(String key) {
        return expiries.get(key);
    }
}
