package com.tomatomall.cache;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.tomatomall.entity.TomatomallGoods;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.redis.connection.DefaultMessage;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.serializer.RedisSerializer;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class MultiLevelCacheTest {

    private Cache<String, Object> localCache;
    private RedisTemplate<String, Object> redisTemplate;
    private ValueOperations<String, Object> valueOps;
    private CacheProperties cacheProperties;
    private CacheMetricsService metricsService;
    private MultiLevelCacheService multiLevelCacheService;

    @SuppressWarnings("unchecked")
    @BeforeEach
    void setUp() {
        cacheProperties = new CacheProperties();
        cacheProperties.setL1MaxSize(100);
        cacheProperties.setL1ExpireSeconds(300);
        cacheProperties.setL2BaseExpireSeconds(1800);
        cacheProperties.setL2RandomJitterSeconds(300);
        cacheProperties.setL2NullExpireSeconds(120);
        cacheProperties.setLockExpireSeconds(10);
        cacheProperties.setInvalidateTopic("tomatomall:cache:invalidate");

        localCache = Caffeine.newBuilder()
                .maximumSize(cacheProperties.getL1MaxSize())
                .expireAfterWrite(cacheProperties.getL1ExpireSeconds(), TimeUnit.SECONDS)
                .recordStats()
                .build();

        redisTemplate = mock(RedisTemplate.class);
        valueOps = mock(ValueOperations.class);
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        when(valueOps.setIfAbsent(anyString(), any(), anyLong(), eq(TimeUnit.SECONDS))).thenReturn(true);

        metricsService = new CacheMetricsService(localCache);
        multiLevelCacheService = new MultiLevelCacheService(localCache, redisTemplate, cacheProperties, metricsService);
    }

    @Test
    void testL1L2DbFlowAndJitterTtl() {
        String key = MultiLevelCacheService.GOODS_DETAIL_KEY_PREFIX + 10003L;
        TomatomallGoods goods = new TomatomallGoods();
        goods.setGoodsId(10003L);
        goods.setGoodsName("Effective Java");

        when(valueOps.get(key)).thenReturn(null);
        AtomicInteger dbCalls = new AtomicInteger(0);

        // 1st call: miss L1 & L2 -> DB load
        TomatomallGoods r1 = multiLevelCacheService.getOrLoad(key, () -> {
            dbCalls.incrementAndGet();
            return goods;
        });
        assertNotNull(r1);
        assertEquals("Effective Java", r1.getGoodsName());
        assertEquals(1, dbCalls.get());

        // Verify jittered TTL written to Redis (1800..2100s)
        ArgumentCaptor<Long> ttlCaptor = ArgumentCaptor.forClass(Long.class);
        verify(valueOps).set(eq(key), eq(goods), ttlCaptor.capture(), eq(TimeUnit.SECONDS));
        assertTrue(ttlCaptor.getValue() >= 1800L && ttlCaptor.getValue() <= 2100L);

        // 2nd call: hits L1 Caffeine directly
        TomatomallGoods r2 = multiLevelCacheService.getOrLoad(key, () -> {
            dbCalls.incrementAndGet();
            return goods;
        });
        assertEquals(goods, r2);
        assertEquals(1, dbCalls.get());

        // 3rd call after L1 eviction: hits L2 Redis and backfills L1
        localCache.invalidate(key);
        when(valueOps.get(key)).thenReturn(goods);
        TomatomallGoods r3 = multiLevelCacheService.getOrLoad(key, () -> {
            dbCalls.incrementAndGet();
            return goods;
        });
        assertEquals(goods, r3);
        assertEquals(1, dbCalls.get());
        assertNotNull(localCache.getIfPresent(key));

        Map<String, Object> snapshot = metricsService.snapshot();
        assertEquals(3L, snapshot.get("totalRequests"));
        assertEquals(1L, snapshot.get("l1Hits"));
        assertEquals(1L, snapshot.get("l2Hits"));
        assertEquals(1L, snapshot.get("dbLoads"));
    }

    @Test
    void testAntiPenetrationNullSentinel() {
        String key = MultiLevelCacheService.GOODS_DETAIL_KEY_PREFIX + 999999L;
        when(valueOps.get(key)).thenReturn(null);
        AtomicInteger dbCalls = new AtomicInteger(0);

        TomatomallGoods r1 = multiLevelCacheService.getOrLoad(key, () -> {
            dbCalls.incrementAndGet();
            return null;
        });
        assertNull(r1);
        assertEquals(1, dbCalls.get());

        verify(valueOps).set(eq(key), isA(NullCacheValue.class), eq(120L), eq(TimeUnit.SECONDS));

        // 2nd call hits L1 null sentinel -> DB is not queried again
        TomatomallGoods r2 = multiLevelCacheService.getOrLoad(key, () -> {
            dbCalls.incrementAndGet();
            return null;
        });
        assertNull(r2);
        assertEquals(1, dbCalls.get());
        assertEquals(1L, metricsService.snapshot().get("nullSentinelHits"));
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    @Test
    void testEvictPublishesAndSubscriberClearsL1() {
        String key = MultiLevelCacheService.GOODS_DETAIL_KEY_PREFIX + 10003L;
        localCache.put(key, new TomatomallGoods());

        multiLevelCacheService.evict(key);
        verify(redisTemplate).delete(key);
        verify(redisTemplate).convertAndSend(eq("tomatomall:cache:invalidate"), isA(CacheInvalidationMessage.class));
        assertNull(localCache.getIfPresent(key));

        // Simulate another node receiving Pub/Sub message
        localCache.put(key, new TomatomallGoods());
        RedisSerializer serializer = mock(RedisSerializer.class);
        when(redisTemplate.getValueSerializer()).thenReturn(serializer);
        when(serializer.deserialize(any())).thenReturn(new CacheInvalidationMessage(key, false));

        CacheInvalidationSubscriber subscriber = new CacheInvalidationSubscriber(localCache, redisTemplate);
        subscriber.onMessage(new DefaultMessage(
                "tomatomall:cache:invalidate".getBytes(StandardCharsets.UTF_8),
                "{}".getBytes(StandardCharsets.UTF_8)), null);

        assertNull(localCache.getIfPresent(key));
    }
}
