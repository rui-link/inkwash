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
package top.ruilink.inkwash.security.guard;

import java.time.Duration;
import java.util.concurrent.TimeUnit;

import org.springframework.stereotype.Service;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;

import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;

/**
 * Fixed-window rate limiting built on Bucket4j. Buckets live in a bounded,
 * idle-expiring cache so a high-cardinality stream of keys (attacker-supplied
 * IPs/phone numbers) cannot grow the heap without limit.
 *
 * <p>
 * Quotas remain per-instance. The shipped Nginx gateway adds a shared
 * {@code limit_req} backstop on {@code /api/auth/*}; custom gateways must do the
 * same when scaling {@code api} to multiple replicas.
 *
 * @author Dyllon
 * @since 0.5.1
 */
@Service
public class RateLimiterService {

    private static final int MAX_BUCKETS = 10_000;

    // Longer than the longest configured window (codePhoneDaily = 24h) so idle
    // eviction never shortens a quota; the size cap is what bounds memory.
    private static final Duration BUCKET_IDLE_TTL = Duration.ofHours(25);

    private final Cache<String, Bucket> buckets = Caffeine.newBuilder().maximumSize(MAX_BUCKETS)
        .expireAfterAccess(BUCKET_IDLE_TTL.toNanos(), TimeUnit.NANOSECONDS).build();

    /**
     * Try to take one token from the bucket identified by {@code key} with the
     * given quota.
     *
     * @param key             fully qualified dimension key, e.g. {@code rl:login-ip:1.2.3.4}
     * @param count           requests allowed per window
     * @param durationSeconds window length in seconds
     * @return true when the request is within quota, false when it should be rejected
     */
    public boolean tryConsume(String key, int count, int durationSeconds) {
        Bucket bucket = buckets.get(key,
            _ -> Bucket.builder()
                .addLimit(Bandwidth.builder().capacity(count)
                    .refillGreedy(count, Duration.ofSeconds(durationSeconds)).build())
                .build());
        return bucket.tryConsume(1);
    }

    /** Number of live buckets after pending maintenance; used to verify the size bound. */
    int liveBucketCount() {
        buckets.cleanUp();
        return (int) buckets.estimatedSize();
    }
}
