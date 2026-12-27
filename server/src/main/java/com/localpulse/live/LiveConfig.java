package com.localpulse.live;

import java.nio.charset.StandardCharsets;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;

@Configuration
class LiveConfig {

    @Bean
    RedisMessageListenerContainer liveListener(RedisConnectionFactory factory, LiveUpdates updates) {
        RedisMessageListenerContainer container = new RedisMessageListenerContainer();
        container.setConnectionFactory(factory);
        container.addMessageListener(
                (message, pattern) -> updates.deliver(new String(message.getBody(), StandardCharsets.UTF_8)),
                new ChannelTopic(LiveUpdates.CHANNEL));
        return container;
    }
}
