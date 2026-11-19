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
package top.ruilink.inkwash.base.service;

import java.time.Duration;

/**
 * Unified cache service interface, backed by Caffeine in dev and Redis in prod.
 *
 * @author Dyllon
 * @since 0.5.1
 */
public interface CacheService {

    void put(String key, Object value, Duration ttl);

    /**
     * Atomically writes only when the key is absent. Returns {@code true} when this
     * call inserted the value (winner is decided by the backend, Redis via SET NX
     * EX). The winner owns the entry and its TTL later writers cannot extend it.
     */
    boolean putIfAbsent(String key, Object value, Duration ttl);

    void put(String key, Object value);

    <T> T get(String key, Class<T> type);

    /**
     * Returns the value deserialized into its natural object shape, never the
     * backend's wire representation.
     */
    Object get(String key);

    void evict(String key);

    /**
     * Atomically reads and removes a key, returning the value only to the caller
     * that won the race. Redis uses {@code GETDEL}; Caffeine removes under the
     * native map's lock. Used for single-use artefacts such as QR login tickets,
     * where two concurrent redemptions must not both succeed.
     */
    <T> T getAndDelete(String key, Class<T> type);

    boolean hasKey(String key);

    void increment(String key, long delta);

    /**
     * Arms (or re-arms) a TTL for an existing or future key, so counter-style keys
     * created outside {@link #put} stay bounded. Returns {@code false} in Redis
     * when the key does not exist; the Caffeine back-end schedules eviction and
     * also applies to keys written afterwards.
     */
    boolean expire(String key, Duration ttl);

    Long getIncrement(String key);

    /**
     * Atomically adds a member to the set stored under {@code key} and (re)arms
     * its TTL. Set semantics avoid the lost-update races of read-modify-write
     * list indexes: two concurrent writers both survive.
     */
    void sAdd(String key, String value, Duration ttl);

    /**
     * Returns a detached snapshot of the set stored under {@code key}; an
     * absent key yields an empty set.
     */
    java.util.Set<String> sMembers(String key);
}
