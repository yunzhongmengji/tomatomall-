package com.tomatomall.cache;

import org.springframework.boot.actuate.endpoint.annotation.DeleteOperation;
import org.springframework.boot.actuate.endpoint.annotation.Endpoint;
import org.springframework.boot.actuate.endpoint.annotation.ReadOperation;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.Map;

@Component
@Endpoint(id = "cacheStats")
public class CacheStatsEndpoint {

    private final CacheMetricsService cacheMetricsService;

    public CacheStatsEndpoint(CacheMetricsService cacheMetricsService) {
        this.cacheMetricsService = cacheMetricsService;
    }

    @ReadOperation
    public Map<String, Object> getCacheStats() {
        return cacheMetricsService.snapshot();
    }

    @DeleteOperation
    public Map<String, String> resetCacheStats() {
        cacheMetricsService.reset();
        return Collections.singletonMap("status", "reset");
    }
}
