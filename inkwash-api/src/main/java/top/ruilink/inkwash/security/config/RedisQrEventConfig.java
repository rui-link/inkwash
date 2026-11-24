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
package top.ruilink.inkwash.security.config;

import static top.ruilink.inkwash.base.consts.CacheConsts.CACHE_TYPE_PROPERTY;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;

import top.ruilink.inkwash.security.adapter.RedisQrEventBroadcaster;

/**
 * Subscribes every instance to the QR confirmation channel when the shared
 * Redis cache is enabled.
 *
 * @author Dyllon
 * @since 0.5.1
 */
@Configuration
@ConditionalOnProperty(name = CACHE_TYPE_PROPERTY, havingValue = "redis")
public class RedisQrEventConfig {

    @Bean
    public RedisMessageListenerContainer qrEventListenerContainer(RedisConnectionFactory connectionFactory,
        RedisQrEventBroadcaster broadcaster) {
        RedisMessageListenerContainer container = new RedisMessageListenerContainer();
        container.setConnectionFactory(connectionFactory);
        container.addMessageListener(broadcaster, new ChannelTopic(RedisQrEventBroadcaster.CHANNEL));
        return container;
    }
}
