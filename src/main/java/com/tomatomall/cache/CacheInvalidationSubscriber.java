package com.tomatomall.cache;

import com.github.benmanes.caffeine.cache.Cache;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.connection.Message;
import org.springframework.data.redis.connection.MessageListener;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

@Component
public class CacheInvalidationSubscriber implements MessageListener {

    private static final Logger logger = LoggerFactory.getLogger(CacheInvalidationSubscriber.class);

    private final Cache<String, Object> localCaffeineCache;
    private final RedisTemplate<String, Object> redisTemplate;

    public CacheInvalidationSubscriber(Cache<String, Object> localCaffeineCache,
                                       RedisTemplate<String, Object> redisTemplate) {
        this.localCaffeineCache = localCaffeineCache;
        this.redisTemplate = redisTemplate;
    }

    @Override
    public void onMessage(Message message, byte[] pattern) {
        try {
            Object deserialized = redisTemplate.getValueSerializer().deserialize(message.getBody());
            if (!(deserialized instanceof CacheInvalidationMessage)) {
                return;
            }
            CacheInvalidationMessage invalidation = (CacheInvalidationMessage) deserialized;
            String key = invalidation.getCacheKey();
            if (!StringUtils.hasText(key)) {
                return;
            }
            if (invalidation.isPrefixMatch()) {
                localCaffeineCache.asMap().keySet().removeIf(k -> k.startsWith(key));
                logger.info("[Cache-PubSub] Evicted L1(Caffeine) keys by prefix={}", key);
            } else {
                localCaffeineCache.invalidate(key);
                logger.info("[Cache-PubSub] Evicted L1(Caffeine) key={}", key);
            }
        } catch (Exception ex) {
            logger.error("[Cache-PubSub] Failed to process cache invalidation message", ex);
        }
    }
}
