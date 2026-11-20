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
package top.ruilink.inkwash.base.service.impl;

import java.time.Duration;
import java.util.List;
import java.util.Set;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Service;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

import lombok.extern.slf4j.Slf4j;
import top.ruilink.inkwash.base.service.CacheService;

/**
 * Redis-backed cache service implementation, selected by the prod profile
 * setting {@code cache.type=redis}.
 *
 * @author Dyllon
 * @since 0.5.1
 */
@Slf4j
@Service
@ConditionalOnProperty(name = "cache.type", havingValue = "redis")
public class RedisCacheServiceImpl implements CacheService {

    /**
     * SADD and PEXPIRE in one round trip: a crash between the two commands can
     * otherwise leave an index key with no TTL that never gets reclaimed.
     */
    private static final RedisScript<Long> ATOM_ADD_SCRIPT = new DefaultRedisScript<>(
        "redis.call('SADD', KEYS[1], ARGV[1])\n"
            + "redis.call('PEXPIRE', KEYS[1], ARGV[2])\n"
            + "return 1", Long.class);

    private final StringRedisTemplate redisTemplate;
    private final JsonMapper objectMapper;

    public RedisCacheServiceImpl(StringRedisTemplate redisTemplate, JsonMapper objectMapper) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
    }

    @Override
    public void put(String key, Object value, Duration ttl) {
        try {
            String json = objectMapper.writeValueAsString(value);
            redisTemplate.opsForValue().set(key, json, ttl);
        } catch (JacksonException e) {
            log.error("缓存序列化失败, key={}", key, e);
            throw new IllegalStateException("缓存序列化失败, key=" + key, e);
        }
    }

    @Override
    public boolean putIfAbsent(String key, Object value, Duration ttl) {
        Boolean inserted;
        try {
            String json = objectMapper.writeValueAsString(value);
            inserted = redisTemplate.opsForValue().setIfAbsent(key, json, ttl);
        } catch (JacksonException e) {
            log.error("缓存序列化失败, key={}", key, e);
            throw new IllegalStateException("缓存序列化失败, key=" + key, e);
        }
        return Boolean.TRUE.equals(inserted);
    }

    @Override
    public <T> T get(String key, Class<T> type) {
        String json = redisTemplate.opsForValue().get(key);
        if (json == null)
            return null;
        try {
            return objectMapper.readValue(json, type);
        } catch (JacksonException e) {
            log.error("缓存反序列化失败, key={}", key, e);
            return null;
        }
    }

    @Override
    public Object get(String key) {
        String json = redisTemplate.opsForValue().get(key);
        if (json == null)
            return null;
        try {
            return objectMapper.readValue(json, Object.class);
        } catch (JacksonException e) {
            log.error("缓存反序列化失败, key={}", key, e);
            return null;
        }
    }

    @Override
    public void delete(String key) {
        redisTemplate.delete(key);
    }

    @Override
    public <T> T getAndRemove(String key, Class<T> type) {
        String json = redisTemplate.opsForValue().getAndDelete(key);
        if (json == null) {
            return null;
        }
        try {
            return objectMapper.readValue(json, type);
        } catch (JacksonException e) {
            log.error("缓存反序列化失败, key={}", key, e);
            return null;
        }
    }

    @Override
    public boolean containsKey(String key) {
        return Boolean.TRUE.equals(redisTemplate.hasKey(key));
    }

    @Override
    public void increment(String key, long delta) {
        redisTemplate.opsForValue().increment(key, delta);
    }

    @Override
    public boolean expire(String key, Duration ttl) {
        return Boolean.TRUE.equals(redisTemplate.expire(key, ttl));
    }

    @Override
    public Long getLong(String key) {
        String val = redisTemplate.opsForValue().get(key);
        if (val == null)
            return null;
        try {
            return Long.parseLong(val);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    @Override
    public void atomAdd(String key, String value, Duration ttl) {
        // Re-arm on every add: the family stays alive for refreshTtl since the
        // latest login, mirroring the Caffeine back-end's eviction reschedule.
        // The script makes add + TTL one indivisible operation.
        redisTemplate.execute(ATOM_ADD_SCRIPT, List.of(key), value, String.valueOf(Math.max(1L, ttl.toMillis())));
    }

    @Override
    public java.util.Set<String> atomMembers(String key) {
        Set<String> members = redisTemplate.opsForSet().members(key);
        return members == null ? java.util.Set.of() : members;
    }
}
