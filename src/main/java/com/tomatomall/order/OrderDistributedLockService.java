package com.tomatomall.order;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.scripting.support.ResourceScriptSource;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.Collections;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * 订单维度 Redis 分布式锁（SETNX + Lua 原子释放），用于防止超时关单与用户支付、定时补偿之间产生并发冲突
 */
@Service
public class OrderDistributedLockService {

    private static final Logger logger = LoggerFactory.getLogger(OrderDistributedLockService.class);
    private static final String ORDER_LOCK_PREFIX = "tomatomall:lock:order:";

    private final StringRedisTemplate stringRedisTemplate;
    private final OrderTimeoutProperties orderTimeoutProperties;
    private final DefaultRedisScript<Long> unlockScript;

    public OrderDistributedLockService(StringRedisTemplate stringRedisTemplate,
                                       OrderTimeoutProperties orderTimeoutProperties) {
        this.stringRedisTemplate = stringRedisTemplate;
        this.orderTimeoutProperties = orderTimeoutProperties;
        this.unlockScript = new DefaultRedisScript<>();
        this.unlockScript.setScriptSource(new ResourceScriptSource(new ClassPathResource("lua/unlock.lua")));
        this.unlockScript.setResultType(Long.class);
    }

    public String lockKey(String orderNo) {
        return ORDER_LOCK_PREFIX + orderNo;
    }

    /**
     * 尝试对指定订单加锁，成功返回锁令牌（用于安全释放），失败返回 null
     */
    public String tryLock(String orderNo) {
        String key = lockKey(orderNo);
        String token = UUID.randomUUID().toString();
        Boolean acquired = stringRedisTemplate.opsForValue()
                .setIfAbsent(key, token, orderTimeoutProperties.getLockLeaseSeconds(), TimeUnit.SECONDS);
        return Boolean.TRUE.equals(acquired) ? token : null;
    }

    /**
     * 使用 Lua 脚本原子校验令牌并释放锁，防止误删其他线程持有的锁
     */
    public void unlock(String orderNo, String token) {
        if (!StringUtils.hasText(orderNo) || !StringUtils.hasText(token)) {
            return;
        }
        try {
            stringRedisTemplate.execute(unlockScript, Collections.singletonList(lockKey(orderNo)), token);
        } catch (Exception ex) {
            logger.warn("[Order-Lock] Failed to release lock for orderNo={}: {}", orderNo, ex.getMessage());
        }
    }
}
