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
package top.ruilink.inkwash.security.service.token;

import java.time.Duration;

import top.ruilink.inkwash.base.service.CacheService;
import top.ruilink.inkwash.security.jwt.JwtProperties;

/**
 * Token state protocol seam: the single place that owns how inkwash stores and
 * decides token revocation state in the cache.
 *
 * <p>
 * It sits directly on top of the generic {@link CacheService} and owns every
 * {@code jwt:} state key, the TTL floors and the CAS sequence used by the token
 * lifecycle (refresh rotation, reuse detection, blacklist, per-user revocation).
 * Callers such as {@code TokenServiceImpl} only delegate here; they no longer
 * know any cache key or TTL arithmetic.
 * </p>
 */
public class TokenStateProtocol {

    private static final String KEY_REVOKED = "jwt:revoked:";
    private static final String KEY_CONSUMED = "jwt:consumed:";
    private static final String KEY_BLACKLIST = "jwt:blacklist:";
    private static final String KEY_REVOKED_JTI = "jwt:revoked-jti:";
    private static final String KEY_USER_FAMS = "jwt:user-fams:";
    private static final String KEY_ACTIVE_JTI = "jwt:active-jti:";
    private static final String KEY_FAM_ACCESS_JTIS = "jwt:fam-access-jtis:";

    private static final long REFRESH_TTL_FLOOR_MILLIS = Duration.ofHours(1).toMillis();
    private static final long ACCESS_TTL_FLOOR_MILLIS = Duration.ofMinutes(5).toMillis();

    private final CacheService cache;
    private final JwtProperties properties;

    public TokenStateProtocol(CacheService cache, JwtProperties properties) {
        this.cache = cache;
        this.properties = properties;
    }

    /**
     * Returns whether the whole refresh token family has already been revoked.
     */
    public boolean isFamilyRevoked(String familyId) {
        return cache.containsKey(KEY_REVOKED + familyId);
    }

    /**
     * Atomically consumes a refresh token for rotation. Returns {@code true} when
     * this caller won the CAS; the loser revokes the family and drops the consumed
     * marker, which turns a replayed refresh token into a family-wide denial.
     */
    public boolean tryConsumeRefresh(String jti, String familyId) {
        if (cache.putIfAbsent(KEY_CONSUMED + jti, familyId, refreshTokenTtl())) {
            return true;
        }
        revokeFamily(familyId);
        cache.delete(KEY_CONSUMED + jti);
        return false;
    }

    /**
     * Revokes a whole refresh token family and every access token derived from it.
     */
    public void revokeFamily(String familyId) {
        cache.putEntry(KEY_REVOKED + familyId, true, refreshTokenTtl());
        revokeFamilyAccessJtis(familyId);
    }

    /**
     * Blacklists an access token until its real expiration; nothing is written
     * once the remaining lifetime is not positive anymore.
     */
    public void blacklistAccessToken(String token, long expirationMillis) {
        long ttlMs = expirationMillis - System.currentTimeMillis();
        if (ttlMs > 0) {
            cache.putEntry(KEY_BLACKLIST + token, expirationMillis, Duration.ofMillis(ttlMs));
        }
    }

    /**
     * Returns whether the access token itself is on the blacklist.
     */
    public boolean isAccessTokenBlacklisted(String token) {
        return cache.containsKey(KEY_BLACKLIST + token);
    }

    /**
     * Returns whether the access token id has been revoked (family reuse or
     * per-user revocation).
     */
    public boolean isJtiRevoked(String jti) {
        return cache.containsKey(KEY_REVOKED_JTI + jti);
    }

    /**
     * Revokes every refresh family and active access token minted for a user.
     */
    public void revokeUserTokens(long userId) {
        for (String fam : cache.getSetMembers(KEY_USER_FAMS + userId)) {
            cache.putEntry(KEY_REVOKED + fam, true, refreshTokenTtl());
        }
        for (String jti : cache.getSetMembers(KEY_ACTIVE_JTI + userId)) {
            cache.putEntry(KEY_REVOKED_JTI + jti, true, accessTokenTtl());
        }
    }

    /**
     * Registers a refresh family for a user via atomic set semantics.
     */
    public void trackFamily(long userId, String familyId) {
        cache.addSetMember(KEY_USER_FAMS + userId, familyId, refreshTokenTtl());
    }

    /**
     * Registers an active access jti for a user via atomic set semantics.
     */
    public void trackAccessJti(long userId, String jti) {
        cache.addSetMember(KEY_ACTIVE_JTI + userId, jti, accessTokenTtl());
    }

    /**
     * Registers a family-scoped access jti via atomic set semantics.
     */
    public void trackFamilyAccessJtis(String familyId, String jti) {
        cache.addSetMember(KEY_FAM_ACCESS_JTIS + familyId, jti, refreshTokenTtl());
    }

    /**
     * Revokes every access jti derived from the family.
     */
    public void revokeFamilyAccessJtis(String familyId) {
        for (String jti : cache.getSetMembers(KEY_FAM_ACCESS_JTIS + familyId)) {
            cache.putEntry(KEY_REVOKED_JTI + jti, true, accessTokenTtl());
        }
    }

    /**
     * Refresh-token replay-detection retention, at least one hour even when the
     * configured refresh TTL is tiny.
     */
    private Duration refreshTokenTtl() {
        long configured = properties.getRefreshExpireTime() == null ? 0L : properties.getRefreshExpireTime();
        return Duration.ofMillis(Math.max(configured, REFRESH_TTL_FLOOR_MILLIS));
    }

    /**
     * Access-jti revocation retention, at least five minutes even when the
     * configured access TTL is tiny.
     */
    private Duration accessTokenTtl() {
        long configured = properties.getAccessExpireTime() == null ? 0L : properties.getAccessExpireTime();
        return Duration.ofMillis(Math.max(configured, ACCESS_TTL_FLOOR_MILLIS));
    }
}
