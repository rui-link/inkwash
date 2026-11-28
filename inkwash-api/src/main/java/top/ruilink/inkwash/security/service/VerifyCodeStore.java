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
package top.ruilink.inkwash.security.service;

import java.time.Duration;

import org.springframework.stereotype.Component;

import top.ruilink.inkwash.base.consts.AuthConsts;
import top.ruilink.inkwash.base.service.CacheService;

/**
 * Verification code store shared by SMS and email.
 *
 * <p>
 * Backed by {@link CacheService}, so codes issued by one instance validate on
 * every instance in the cluster (Redis in prod, Caffeine in dev). Codes are
 * consumed once via an atomic get-and-delete, and a per-code attempt counter
 * invalidates the code after repeated failures, which prevents brute force
 * attempts.
 * </p>
 *
 * @author Dyllon
 * @since 0.5.1
 */
@Component
public class VerifyCodeStore {

    private static final int MAX_ATTEMPTS = 5;

    private final CacheService cacheService;

    public VerifyCodeStore(CacheService cacheService) {
        this.cacheService = cacheService;
    }

    /**
     * Stores a verification code that expires after expireMinutes minutes,
     * replacing any previous code and resetting the failure counter.
     */
    public void save(String key, String code, long expireMinutes) {
        Duration ttl = ttlOf(expireMinutes);
        cacheService.putEntry(AuthConsts.VERIFY_CODE_PREFIX + key,
            new Entry(code, System.currentTimeMillis() + ttl.toMillis(), ttl.toSeconds()), ttl);
        cacheService.delete(AuthConsts.VERIFY_CODE_ATTEMPTS_PREFIX + key);
    }

    /**
     * Validates a verification code, consuming it atomically on success and
     * removing it once the error count reaches its limit.
     */
    public boolean verify(String key, String code) {
        if (key == null || code == null) {
            return false;
        }
        Entry entry = cacheService.getEntry(AuthConsts.VERIFY_CODE_PREFIX + key, Entry.class);
        if (entry == null || entry.isExpired()) {
            discard(key);
            return false;
        }
        if (entry.code().equals(code)) {
            Entry claimed = cacheService.getAndRemove(AuthConsts.VERIFY_CODE_PREFIX + key, Entry.class);
            if (claimed != null && claimed.code().equals(code)) {
                cacheService.delete(AuthConsts.VERIFY_CODE_ATTEMPTS_PREFIX + key);
                return true;
            }
            return false;
        }
        cacheService.incrementAndGet(AuthConsts.VERIFY_CODE_ATTEMPTS_PREFIX + key, 1);
        cacheService.setTtl(AuthConsts.VERIFY_CODE_ATTEMPTS_PREFIX + key, Duration.ofSeconds(Math.max(1, entry.ttlSeconds())));
        Long attempts = cacheService.getLongValue(AuthConsts.VERIFY_CODE_ATTEMPTS_PREFIX + key);
        if (attempts != null && attempts >= MAX_ATTEMPTS) {
            discard(key);
        }
        return false;
    }

    public void clear(String key) {
        discard(key);
    }

    private void discard(String key) {
        cacheService.getAndRemove(AuthConsts.VERIFY_CODE_PREFIX + key, Entry.class);
        cacheService.delete(AuthConsts.VERIFY_CODE_ATTEMPTS_PREFIX + key);
    }

    private static Duration ttlOf(long expireMinutes) {
        // A non-positive window still needs a real TTL: the value is logically
        // expired immediately, but the backend rejects a zero-length TTL.
        return expireMinutes <= 0 ? Duration.ofMillis(1) : Duration.ofMinutes(expireMinutes);
    }

    private record Entry(String code, long expiresAtEpochMillis, long ttlSeconds) {

        boolean isExpired() {
            return expiresAtEpochMillis <= System.currentTimeMillis();
        }
    }
}
