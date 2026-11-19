package top.ruilink.inkwash.security.service.impl;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.data.redis.connection.DefaultMessage;
import org.springframework.data.redis.core.StringRedisTemplate;

import top.ruilink.inkwash.security.service.QrEventSink;

/**
 * Redis pub/sub fan-out unit tests.
 *
 * @author Dyllon
 * @since 0.5.1
 */
class RedisQrEventBroadcasterTest {

    private final StringRedisTemplate redisTemplate = mock(StringRedisTemplate.class);

    @Test
    @DisplayName("publishConfirmed 只把 qrCodeId 发到频道，不带凭证")
    void publishConfirmed_sendsOnlyQrCodeId() {
        RedisQrEventBroadcaster broadcaster = new RedisQrEventBroadcaster(redisTemplate,
            sinkProvider(mock(QrEventSink.class)));

        broadcaster.publishConfirmed("qr-1");

        verify(redisTemplate).convertAndSend(RedisQrEventBroadcaster.CHANNEL, "qr-1");
    }

    @Test
    @DisplayName("收到频道消息后投递到本实例的 SSE sink")
    void onMessage_deliversToLocalSink() {
        QrEventSink sink = mock(QrEventSink.class);
        RedisQrEventBroadcaster broadcaster = new RedisQrEventBroadcaster(redisTemplate, sinkProvider(sink));

        broadcaster.onMessage(message("qr-1"), null);

        verify(sink).deliverConfirmed("qr-1");
    }

    @Test
    @DisplayName("投递异常不向监听容器抛出，避免整条订阅被重启")
    void onMessage_whenSinkThrows_doesNotPropagate() {
        QrEventSink sink = mock(QrEventSink.class);
        doThrow(new IllegalStateException("boom")).when(sink).deliverConfirmed("qr-1");
        RedisQrEventBroadcaster broadcaster = new RedisQrEventBroadcaster(redisTemplate, sinkProvider(sink));

        assertDoesNotThrow(() -> broadcaster.onMessage(message("qr-1"), null));
    }

    private static DefaultMessage message(String body) {
        return new DefaultMessage("inkwash:qr:confirmed".getBytes(StandardCharsets.UTF_8),
            body.getBytes(StandardCharsets.UTF_8));
    }

    private static ObjectProvider<QrEventSink> sinkProvider(QrEventSink sink) {
        DefaultListableBeanFactory factory = new DefaultListableBeanFactory();
        factory.registerSingleton("sink", sink);
        return factory.getBeanProvider(QrEventSink.class);
    }
}
