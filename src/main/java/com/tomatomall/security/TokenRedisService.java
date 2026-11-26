package com.tomatomall.security;

import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.concurrent.TimeUnit;

@Service
public class TokenRedisService {

    private static final String REFRESH_KEY_PREFIX = "tomatomall:auth:refresh:";
    private static final String BLACKLIST_KEY_PREFIX = "tomatomall:auth:blacklist:";

    private final RedisTemplate<String, Object> redisTemplate;

    public TokenRedisService(RedisTemplate<String, Object> redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    private String refreshKey(String userType, Long userId) {
        return REFRESH_KEY_PREFIX + userType + ":" + userId;
    }

    private String blacklistKey(String jti) {
        return BLACKLIST_KEY_PREFIX + jti;
    }

    public void saveRefreshToken(String userType, Long userId, String refreshToken, long expireSeconds) {
        redisTemplate.opsForValue().set(refreshKey(userType, userId), refreshToken, expireSeconds, TimeUnit.SECONDS);
    }

    public String getRefreshToken(String userType, Long userId) {
        Object val = redisTemplate.opsForValue().get(refreshKey(userType, userId));
        return val == null ? null : val.toString();
    }

    public void deleteRefreshToken(String userType, Long userId) {
        redisTemplate.delete(refreshKey(userType, userId));
    }

    public void blacklistAccessToken(String jti, long remainingMillis) {
        if (!StringUtils.hasText(jti) || remainingMillis <= 0L) {
            return;
        }
        redisTemplate.opsForValue().set(blacklistKey(jti), "1", remainingMillis, TimeUnit.MILLISECONDS);
    }

    public boolean isBlacklisted(String jti) {
        if (!StringUtils.hasText(jti)) {
            return false;
        }
        Boolean exists = redisTemplate.hasKey(blacklistKey(jti));
        return Boolean.TRUE.equals(exists);
    }
}
