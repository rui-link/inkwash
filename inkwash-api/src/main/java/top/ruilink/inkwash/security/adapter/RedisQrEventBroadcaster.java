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
package top.ruilink.inkwash.security.adapter;

import static top.ruilink.inkwash.base.consts.CacheConsts.CACHE_TYPE_PROPERTY;

import java.nio.charset.StandardCharsets;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.redis.connection.Message;
import org.springframework.data.redis.connection.MessageListener;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import lombok.extern.slf4j.Slf4j;
import top.ruilink.inkwash.security.service.QrEventBroadcaster;
import top.ruilink.inkwash.security.service.QrEventSink;

/**
 * Redis pub/sub fan-out for QR login confirmations, active when
 * {@code cache.type=redis}.
 *
 * <p>
 * The message body is only the {@code qrCodeId}. The receiving instance re-reads
 * the credential from the shared cache, so no secret travels through the pub/sub
 * channel.
 * </p>
 *
 * @author Dyllon
 * @since 0.5.1
 */
@Slf4j
@Component
@ConditionalOnProperty(name = CACHE_TYPE_PROPERTY, havingValue = "redis")
public class RedisQrEventBroadcaster implements QrEventBroadcaster, MessageListener {

    public static final String CHANNEL = "inkwash:qr:confirmed";

    private final StringRedisTemplate redisTemplate;

    private final ObjectProvider<QrEventSink> sink;

    public RedisQrEventBroadcaster(StringRedisTemplate redisTemplate, ObjectProvider<QrEventSink> sink) {
        this.redisTemplate = redisTemplate;
        this.sink = sink;
    }

    @Override
    public void publishConfirmed(String qrCodeId) {
        redisTemplate.convertAndSend(CHANNEL, qrCodeId);
    }

    @Override
    public void onMessage(Message message, byte[] pattern) {
        String qrCodeId = new String(message.getBody(), StandardCharsets.UTF_8);
        try {
            sink.getObject().deliverConfirmed(qrCodeId);
        } catch (RuntimeException e) {
            log.warn("二维码确认事件投递失败, qrCodeId={}, error={}", qrCodeId, e.getMessage());
        }
    }
}
