package com.tomatomall.cache;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.stats.CacheStats;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.atomic.LongAdder;

@Service
public class CacheMetricsService {

    private final LongAdder l1Hits = new LongAdder();
    private final LongAdder l2Hits = new LongAdder();
    private final LongAdder dbLoads = new LongAdder();
    private final LongAdder nullHits = new LongAdder();

    private final Cache<String, Object> localCaffeineCache;

    public CacheMetricsService(Cache<String, Object> localCaffeineCache) {
        this.localCaffeineCache = localCaffeineCache;
    }

    public void recordL1Hit() {
        l1Hits.increment();
    }

    public void recordL2Hit() {
        l2Hits.increment();
    }

    public void recordDbLoad() {
        dbLoads.increment();
    }

    public void recordNullHit() {
        nullHits.increment();
    }

    public void reset() {
        l1Hits.reset();
        l2Hits.reset();
        dbLoads.reset();
        nullHits.reset();
    }

    public Map<String, Object> snapshot() {
        long l1 = l1Hits.sum();
        long l2 = l2Hits.sum();
        long db = dbLoads.sum();
        long total = l1 + l2 + db;

        Map<String, Object> stats = new LinkedHashMap<>();
        stats.put("totalRequests", total);
        stats.put("l1Hits", l1);
        stats.put("l2Hits", l2);
        stats.put("dbLoads", db);
        stats.put("nullSentinelHits", nullHits.sum());
        stats.put("l1HitRate", formatRate(l1, total));
        stats.put("l2HitRate", formatRate(l2, total));
        stats.put("overallCacheHitRate", formatRate(l1 + l2, total));

        CacheStats caffeineStats = localCaffeineCache.stats();
        Map<String, Object> l1Native = new LinkedHashMap<>();
        l1Native.put("estimatedSize", localCaffeineCache.estimatedSize());
        l1Native.put("hitCount", caffeineStats.hitCount());
        l1Native.put("missCount", caffeineStats.missCount());
        l1Native.put("evictionCount", caffeineStats.evictionCount());
        l1Native.put("hitRate", String.format("%.2f%%", caffeineStats.hitRate() * 100.0));
        stats.put("caffeineNative", l1Native);
        return stats;
    }

    private String formatRate(long numerator, long denominator) {
        if (denominator <= 0) {
            return "0.00%";
        }
        return String.format("%.2f%%", (numerator * 100.0) / denominator);
    }
}
