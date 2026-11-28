package top.ruilink.inkwash.base.service.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.core.script.RedisScript;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/**
 * Redis cache service serialization unit tests.
 *
 * @author Dyllon
 * @since 0.5.1
 */
@ExtendWith(MockitoExtension.class)
class RedisCacheServiceImplTest {

    @Mock
    private StringRedisTemplate redisTemplate;
    @Mock
    private JsonMapper objectMapper;
    @Mock
    private ValueOperations<String, String> ops;

    private RedisCacheServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new RedisCacheServiceImpl(redisTemplate, objectMapper);
    }

    private static JacksonException serializeFailure() {
        return JacksonException.wrapWithPath(new IllegalStateException("boom"), "value", "value");
    }

    @Test
    @DisplayName("序列化失败时 put 抛异常，不静默丢弃")
    void put_serializationFailure_throws() {
        when(objectMapper.writeValueAsString(any())).thenThrow(serializeFailure());

        assertThrows(IllegalStateException.class, () -> service.putEntry("k", "v", Duration.ofSeconds(10)));
        verify(redisTemplate, never()).opsForValue();
    }

    @Test
    @DisplayName("put 成功写入 Redis")
    void put_success_writesWithTtl() {
        when(objectMapper.writeValueAsString("v")).thenReturn("\"v\"");
        when(redisTemplate.opsForValue()).thenReturn(ops);

        service.putEntry("k", "v", Duration.ofSeconds(10));

        verify(ops).set("k", "\"v\"", Duration.ofSeconds(10));
    }

    @Test
    @DisplayName("putIfAbsent 委托 SET NX EX，键空闲返回 true")
    void putIfAbsent_whenAbsent_returnsTrue() {
        when(objectMapper.writeValueAsString("v")).thenReturn("\"v\"");
        when(redisTemplate.opsForValue()).thenReturn(ops);
        when(ops.setIfAbsent("k", "\"v\"", Duration.ofSeconds(10))).thenReturn(true);

        assertTrue(service.putIfAbsent("k", "v", Duration.ofSeconds(10)));

        verify(ops).setIfAbsent("k", "\"v\"", Duration.ofSeconds(10));
    }

    @Test
    @DisplayName("putIfAbsent 键已存在返回 false 且不覆盖")
    void putIfAbsent_whenPresent_returnsFalse() {
        when(objectMapper.writeValueAsString("v")).thenReturn("\"v\"");
        when(redisTemplate.opsForValue()).thenReturn(ops);
        when(ops.setIfAbsent("k", "\"v\"", Duration.ofSeconds(10))).thenReturn(false);

        assertFalse(service.putIfAbsent("k", "v", Duration.ofSeconds(10)));

        verify(ops, never()).set(anyString(), anyString(), any(Duration.class));
    }

    @Test
    @DisplayName("putIfAbsent 序列化失败抛异常")
    void putIfAbsent_serializationFailure_throws() {
        when(objectMapper.writeValueAsString(any())).thenThrow(serializeFailure());

        assertThrows(IllegalStateException.class, () -> service.putIfAbsent("k", "v", Duration.ofSeconds(10)));
    }

    @Test
    @DisplayName("setTtl 委托 redisTemplate 设置 TTL")
    void setTtl_whenKeyExpires_returnsTrue() {
        when(redisTemplate.expire("k", Duration.ofSeconds(10))).thenReturn(true);

        assertTrue(service.setTtl("k", Duration.ofSeconds(10)));

        verify(redisTemplate).expire("k", Duration.ofSeconds(10));
    }

    @Test
    @DisplayName("setTtl 键不存在返回 false")
    void setTtl_whenKeyMissing_returnsFalse() {
        when(redisTemplate.expire("k", Duration.ofSeconds(10))).thenReturn(false);

        assertFalse(service.setTtl("k", Duration.ofSeconds(10)));
    }

    @Test
    @DisplayName("get(Object.class) 与 Caffeine 实现同语义：返回反序列化后的对象而不是原始 JSON 串")
    void get_objectType_returnsDeserializedObject() {
        // 真实 JsonMapper，避免用 mock 断言 mock：这里验证的是「Redis 读取也交出对象」
        StringRedisTemplate template = mock(StringRedisTemplate.class);
        when(template.opsForValue()).thenReturn(ops);
        when(ops.get("jwt:user-fams:1")).thenReturn("[\"fam-1\",\"fam-2\"]");

        Object value = new RedisCacheServiceImpl(template, JsonMapper.builder().build()).getEntry("jwt:user-fams:1",
            Object.class);

        assertInstanceOf(List.class, value, "get(Object.class) 必须返回 List，否则 revokeAllForUser 读到空索引");
    }

    @Test
    @DisplayName("addSetMember 用单条 Lua 同时写集合与 TTL，不再两步分离")
    void addSetMember_usesAtomicScript() {
        when(redisTemplate.execute(any(RedisScript.class), anyList(), anyString(), anyString())).thenReturn(1L);

        service.addSetMember("jwt:user-fams:1", "fam-1", Duration.ofHours(1));

        verify(redisTemplate).execute(any(RedisScript.class), eq(List.of("jwt:user-fams:1")), eq("fam-1"),
            eq("3600000"));
        verify(redisTemplate, never()).opsForSet();
        verify(redisTemplate, never()).expire(anyString(), any(Duration.class));
    }

    @Test
    @DisplayName("getSetMembers 返回 Redis 集合，空/缺失返回空集")
    void getSetMembers_returnsMembersOrEmpty() {
        org.springframework.data.redis.core.SetOperations<String, String> setOps =
            org.mockito.Mockito.mock(org.springframework.data.redis.core.SetOperations.class);
        when(redisTemplate.opsForSet()).thenReturn(setOps);
        when(setOps.members("jwt:user-fams:1")).thenReturn(Set.of("fam-1", "fam-2"));

        assertEquals(Set.of("fam-1", "fam-2"), service.getSetMembers("jwt:user-fams:1"));

        when(setOps.members("jwt:missing")).thenReturn(null);
        assertTrue(service.getSetMembers("jwt:missing").isEmpty());
    }

    @Test
    @DisplayName("get(Object.class) 对缓存中的对象返回 Map，保持与 Caffeine 一致的对象语义")
    void get_objectType_returnsMapForJsonObject() {
        StringRedisTemplate template = mock(StringRedisTemplate.class);
        when(template.opsForValue()).thenReturn(ops);
        when(ops.get("k")).thenReturn("{\"a\":1}");

        Object value = new RedisCacheServiceImpl(template, JsonMapper.builder().build()).getEntry("k", Object.class);

        assertInstanceOf(Map.class, value);
    }

    @Test
    @DisplayName("getAndRemove 走 GETDEL 并反序列化为目标类型")
    void getAndRemove_usesGetDelAndDeserializes() {
        StringRedisTemplate template = mock(StringRedisTemplate.class);
        when(template.opsForValue()).thenReturn(ops);
        when(ops.getAndDelete("auth:qr:ticket:t1")).thenReturn("\"payload\"");

        String value = new RedisCacheServiceImpl(template, JsonMapper.builder().build())
            .getAndRemove("auth:qr:ticket:t1", String.class);

        assertEquals("payload", value);
    }

    @Test
    @DisplayName("getAndRemove 键不存在返回 null")
    void getAndRemove_missing_returnsNull() {
        when(redisTemplate.opsForValue()).thenReturn(ops);
        when(ops.getAndDelete("k")).thenReturn(null);

        assertNull(service.getAndRemove("k", String.class));
    }

    @Test
    @DisplayName("反序列化失败时读取返回 null（读缺失只记录日志）")
    void get_deserializationFailure_returnsNull() {
        when(redisTemplate.opsForValue()).thenReturn(ops);
        when(ops.get("k")).thenReturn("{bad json");
        when(objectMapper.readValue("{bad json", String.class)).thenThrow(serializeFailure());

        assertNull(service.getEntry("k", String.class));
    }
}
