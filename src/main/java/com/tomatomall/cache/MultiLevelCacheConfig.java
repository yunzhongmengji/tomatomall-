package com.tomatomall.cache;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;

import java.util.concurrent.TimeUnit;

@Configuration
public class MultiLevelCacheConfig {

    @Bean
    public Cache<String, Object> localCaffeineCache(CacheProperties cacheProperties) {
        return Caffeine.newBuilder()
                .maximumSize(cacheProperties.getL1MaxSize())
                .expireAfterWrite(cacheProperties.getL1ExpireSeconds(), TimeUnit.SECONDS)
                .recordStats()
                .build();
    }

    @Bean
    public RedisMessageListenerContainer cacheInvalidationListenerContainer(
            RedisConnectionFactory connectionFactory,
            CacheInvalidationSubscriber cacheInvalidationSubscriber,
            CacheProperties cacheProperties) {
        RedisMessageListenerContainer container = new RedisMessageListenerContainer();
        container.setConnectionFactory(connectionFactory);
        container.addMessageListener(cacheInvalidationSubscriber, new ChannelTopic(cacheProperties.getInvalidateTopic()));
        return container;
    }
}
