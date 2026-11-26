package com.tomatomall.cache;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Data
@Component
@ConfigurationProperties(prefix = "tomatomall.cache")
public class CacheProperties {

    private long l1MaxSize = 1000L;

    private long l1ExpireSeconds = 300L;

    private long l2BaseExpireSeconds = 1800L;

    private long l2RandomJitterSeconds = 300L;

    private long l2NullExpireSeconds = 120L;

    private long lockExpireSeconds = 10L;

    private String invalidateTopic = "tomatomall:cache:invalidate";
}
