package com.tomatomall.stock;

import com.tomatomall.common.TomatomallException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.DigestUtils;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

/**
 * 下单接口防重提交服务：基于 userId + 购物车项/商品特征 + Redis SETNX（3 秒过期）
 */
@Service
public class OrderAntiDupService {

    private static final Logger logger = LoggerFactory.getLogger(OrderAntiDupService.class);
    private static final String ANTI_DUP_KEY_PREFIX = "tomatomall:order:dup:";
    private static final long ANTI_DUP_TTL_SECONDS = 3L;

    private final StringRedisTemplate stringRedisTemplate;

    public OrderAntiDupService(StringRedisTemplate stringRedisTemplate) {
        this.stringRedisTemplate = stringRedisTemplate;
    }

    /**
     * 校验是否为短时间重复提交；若重复则直接抛出业务异常
     */
    public void checkAndLock(Long userId, Long[] cartItemIds) {
        String key = buildAntiDupKey(userId, cartItemIds);
        Boolean acquired = stringRedisTemplate.opsForValue()
                .setIfAbsent(key, "1", ANTI_DUP_TTL_SECONDS, TimeUnit.SECONDS);
        if (!Boolean.TRUE.equals(acquired)) {
            logger.warn("[Order-AntiDup] duplicate submit blocked, userId={} key={}", userId, key);
            TomatomallException.fail("请勿重复提交订单，请稍后再试！");
        }
    }

    public String buildAntiDupKey(Long userId, Long[] cartItemIds) {
        String sortedFeature = Arrays.stream(cartItemIds)
                .sorted()
                .map(String::valueOf)
                .collect(Collectors.joining(","));
        String featureHash = DigestUtils.md5DigestAsHex(sortedFeature.getBytes(StandardCharsets.UTF_8));
        return ANTI_DUP_KEY_PREFIX + userId + ":" + featureHash;
    }
}
