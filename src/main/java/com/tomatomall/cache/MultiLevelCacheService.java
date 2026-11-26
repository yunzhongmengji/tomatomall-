package com.tomatomall.cache;

import com.github.benmanes.caffeine.cache.Cache;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.scripting.support.ResourceScriptSource;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;

import java.util.Collections;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

@Service
public class MultiLevelCacheService {

    private static final Logger logger = LoggerFactory.getLogger(MultiLevelCacheService.class);
    private static final String LOCK_KEY_PREFIX = "tomatomall:lock:cache:";
    private static final int MAX_LOCK_RETRY = 5;
    private static final long LOCK_RETRY_SLEEP_MS = 50L;

    public static final String GOODS_DETAIL_KEY_PREFIX = "tomatomall:goods:detail:";
    public static final String INDEX_GOODS_KEY_PREFIX = "tomatomall:index:goods:";

    private final Cache<String, Object> localCaffeineCache;
    private final RedisTemplate<String, Object> redisTemplate;
    private final CacheProperties cacheProperties;
    private final CacheMetricsService cacheMetricsService;
    private final DefaultRedisScript<Long> unlockScript;

    public MultiLevelCacheService(Cache<String, Object> localCaffeineCache,
                                  RedisTemplate<String, Object> redisTemplate,
                                  CacheProperties cacheProperties,
                                  CacheMetricsService cacheMetricsService) {
        this.localCaffeineCache = localCaffeineCache;
        this.redisTemplate = redisTemplate;
        this.cacheProperties = cacheProperties;
        this.cacheMetricsService = cacheMetricsService;
        this.unlockScript = new DefaultRedisScript<>();
        this.unlockScript.setScriptSource(new ResourceScriptSource(new ClassPathResource("lua/unlock.lua")));
        this.unlockScript.setResultType(Long.class);
    }

    @SuppressWarnings("unchecked")
    public <T> T getOrLoad(String key, Supplier<T> dbLoader) {
        // 1. L1: Caffeine local cache
        Object l1Value = localCaffeineCache.getIfPresent(key);
        if (l1Value != null) {
            cacheMetricsService.recordL1Hit();
            if (l1Value instanceof NullCacheValue) {
                cacheMetricsService.recordNullHit();
                logger.info("[Cache-HIT] level=L1(Caffeine) key={} value=NULL_SENTINEL", key);
                return null;
            }
            logger.info("[Cache-HIT] level=L1(Caffeine) key={}", key);
            return (T) l1Value;
        }

        // 2. L2: Redis distributed cache
        Object l2Value = readFromRedis(key);
        if (l2Value != null) {
            cacheMetricsService.recordL2Hit();
            localCaffeineCache.put(key, l2Value);
            if (l2Value instanceof NullCacheValue) {
                cacheMetricsService.recordNullHit();
                logger.info("[Cache-HIT] level=L2(Redis) key={} value=NULL_SENTINEL", key);
                return null;
            }
            logger.info("[Cache-HIT] level=L2(Redis) key={}", key);
            return (T) l2Value;
        }

        // 3. Cache miss -> acquire distributed mutex lock (anti-breakdown)
        String lockKey = LOCK_KEY_PREFIX + key;
        String lockToken = UUID.randomUUID().toString();
        boolean locked = tryAcquireLock(lockKey, lockToken);
        if (locked) {
            try {
                // Double-check L2 after acquiring lock
                Object doubleCheck = readFromRedis(key);
                if (doubleCheck != null) {
                    cacheMetricsService.recordL2Hit();
                    localCaffeineCache.put(key, doubleCheck);
                    if (doubleCheck instanceof NullCacheValue) {
                        cacheMetricsService.recordNullHit();
                        logger.info("[Cache-HIT] level=L2(Redis-DoubleCheck) key={} value=NULL_SENTINEL", key);
                        return null;
                    }
                    logger.info("[Cache-HIT] level=L2(Redis-DoubleCheck) key={}", key);
                    return (T) doubleCheck;
                }
                return loadFromDbAndPopulate(key, dbLoader);
            } finally {
                releaseLock(lockKey, lockToken);
            }
        }

        // 4. Failed to acquire lock: brief retry waiting for lock holder to backfill L2
        for (int i = 0; i < MAX_LOCK_RETRY; i++) {
            try {
                Thread.sleep(LOCK_RETRY_SLEEP_MS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
            Object retryVal = readFromRedis(key);
            if (retryVal != null) {
                cacheMetricsService.recordL2Hit();
                localCaffeineCache.put(key, retryVal);
                if (retryVal instanceof NullCacheValue) {
                    cacheMetricsService.recordNullHit();
                    logger.info("[Cache-HIT] level=L2(Redis-Retry) key={} value=NULL_SENTINEL", key);
                    return null;
                }
                logger.info("[Cache-HIT] level=L2(Redis-Retry) key={}", key);
                return (T) retryVal;
            }
        }

        // Fallback to DB if lock holder did not populate in time
        return loadFromDbAndPopulate(key, dbLoader);
    }

    public void evict(String key) {
        try {
            redisTemplate.delete(key);
            localCaffeineCache.invalidate(key);
            redisTemplate.convertAndSend(cacheProperties.getInvalidateTopic(), new CacheInvalidationMessage(key, false));
            logger.info("[Cache-EVICT] key={} deleted L2(Redis) & published Pub/Sub invalidation", key);
        } catch (Exception ex) {
            localCaffeineCache.invalidate(key);
            logger.warn("[Cache-EVICT] Redis evict/publish failed for key={}: {}", key, ex.getMessage());
        }
    }

    public void evictByPrefix(String keyPrefix) {
        try {
            Set<String> keys = redisTemplate.keys(keyPrefix + "*");
            if (!CollectionUtils.isEmpty(keys)) {
                redisTemplate.delete(keys);
            }
            localCaffeineCache.asMap().keySet().removeIf(k -> k.startsWith(keyPrefix));
            redisTemplate.convertAndSend(cacheProperties.getInvalidateTopic(), new CacheInvalidationMessage(keyPrefix, true));
            logger.info("[Cache-EVICT] prefix={} deleted L2(Redis) keys={} & published Pub/Sub invalidation",
                    keyPrefix, keys == null ? 0 : keys.size());
        } catch (Exception ex) {
            localCaffeineCache.asMap().keySet().removeIf(k -> k.startsWith(keyPrefix));
            logger.warn("[Cache-EVICT] Redis prefix evict/publish failed for prefix={}: {}", keyPrefix, ex.getMessage());
        }
    }

    private <T> T loadFromDbAndPopulate(String key, Supplier<T> dbLoader) {
        cacheMetricsService.recordDbLoad();
        logger.info("[Cache-MISS] level=DB(MySQL) key={}", key);
        T dbValue = dbLoader.get();
        if (dbValue == null) {
            // Anti-penetration: cache short-TTL null sentinel in L2 & L1
            long nullTtl = cacheProperties.getL2NullExpireSeconds();
            writeToRedis(key, NullCacheValue.INSTANCE, nullTtl);
            localCaffeineCache.put(key, NullCacheValue.INSTANCE);
            return null;
        }
        // Anti-avalanche: base TTL + random jitter
        long jitter = cacheProperties.getL2RandomJitterSeconds() > 0
                ? ThreadLocalRandom.current().nextLong(cacheProperties.getL2RandomJitterSeconds() + 1)
                : 0L;
        long ttlSeconds = cacheProperties.getL2BaseExpireSeconds() + jitter;
        writeToRedis(key, dbValue, ttlSeconds);
        localCaffeineCache.put(key, dbValue);
        return dbValue;
    }

    private Object readFromRedis(String key) {
        try {
            return redisTemplate.opsForValue().get(key);
        } catch (Exception ex) {
            logger.warn("[Cache-WARN] Redis GET failed for key={}: {}", key, ex.getMessage());
            return null;
        }
    }

    private void writeToRedis(String key, Object value, long ttlSeconds) {
        try {
            redisTemplate.opsForValue().set(key, value, ttlSeconds, TimeUnit.SECONDS);
        } catch (Exception ex) {
            logger.warn("[Cache-WARN] Redis SET failed for key={}: {}", key, ex.getMessage());
        }
    }

    private boolean tryAcquireLock(String lockKey, String lockToken) {
        try {
            Boolean acquired = redisTemplate.opsForValue()
                    .setIfAbsent(lockKey, lockToken, cacheProperties.getLockExpireSeconds(), TimeUnit.SECONDS);
            return Boolean.TRUE.equals(acquired);
        } catch (Exception ex) {
            logger.warn("[Cache-WARN] Redis lock acquire failed for key={}: {}", lockKey, ex.getMessage());
            return true;
        }
    }

    private void releaseLock(String lockKey, String lockToken) {
        try {
            redisTemplate.execute(unlockScript, Collections.singletonList(lockKey), lockToken);
        } catch (Exception ex) {
            logger.warn("[Cache-WARN] Redis lock release failed for key={}: {}", lockKey, ex.getMessage());
        }
    }
}
