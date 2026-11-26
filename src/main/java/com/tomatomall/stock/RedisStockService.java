package com.tomatomall.stock;

import com.tomatomall.common.TomatomallException;
import com.tomatomall.common.ServiceResultEnum;
import com.tomatomall.dao.TomatomallGoodsMapper;
import com.tomatomall.entity.TomatomallGoods;
import com.tomatomall.entity.StockNumDTO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.scripting.support.ResourceScriptSource;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Redis 库存预热、Lua 原子预扣与失败回滚补偿服务
 */
@Service
public class RedisStockService {

    private static final Logger logger = LoggerFactory.getLogger(RedisStockService.class);

    public static final String STOCK_KEY_PREFIX = "stock:goods:";
    public static final long DEDUCT_INSUFFICIENT = -1L;
    public static final long DEDUCT_KEY_NOT_INIT = -2L;

    private final StringRedisTemplate stringRedisTemplate;
    private final TomatomallGoodsMapper tomatomallGoodsMapper;
    private final DefaultRedisScript<Long> stockDeductScript;
    private final DefaultRedisScript<Long> stockRollbackScript;

    public RedisStockService(StringRedisTemplate stringRedisTemplate,
                             TomatomallGoodsMapper tomatomallGoodsMapper) {
        this.stringRedisTemplate = stringRedisTemplate;
        this.tomatomallGoodsMapper = tomatomallGoodsMapper;

        this.stockDeductScript = new DefaultRedisScript<>();
        this.stockDeductScript.setScriptSource(new ResourceScriptSource(new ClassPathResource("lua/stock_deduct.lua")));
        this.stockDeductScript.setResultType(Long.class);

        this.stockRollbackScript = new DefaultRedisScript<>();
        this.stockRollbackScript.setScriptSource(new ResourceScriptSource(new ClassPathResource("lua/stock_rollback.lua")));
        this.stockRollbackScript.setResultType(Long.class);
    }

    public String stockKey(Long goodsId) {
        return STOCK_KEY_PREFIX + goodsId;
    }

    /**
     * 将单个商品库存从 MySQL 同步预热到 Redis（Key: stock:goods:{goodsId}）
     */
    public Integer warmupGoodsStock(Long goodsId) {
        TomatomallGoods goods = tomatomallGoodsMapper.selectByPrimaryKey(goodsId);
        if (goods == null) {
            TomatomallException.fail(ServiceResultEnum.GOODS_NOT_EXIST.getResult());
        }
        int stockNum = goods.getStockNum() == null ? 0 : goods.getStockNum();
        stringRedisTemplate.opsForValue().set(stockKey(goodsId), String.valueOf(stockNum));
        logger.info("[Stock-Warmup] goodsId={} stockNum={} synced to Redis key={}",
                goodsId, stockNum, stockKey(goodsId));
        return stockNum;
    }

    /**
     * 批量预热指定商品库存到 Redis
     */
    public Map<Long, Integer> warmupBatchGoodsStock(List<Long> goodsIds) {
        Map<Long, Integer> result = new LinkedHashMap<>();
        if (CollectionUtils.isEmpty(goodsIds)) {
            return result;
        }
        List<TomatomallGoods> goodsList = tomatomallGoodsMapper.selectByPrimaryKeys(goodsIds);
        if (CollectionUtils.isEmpty(goodsList)) {
            return result;
        }
        for (TomatomallGoods goods : goodsList) {
            int stockNum = goods.getStockNum() == null ? 0 : goods.getStockNum();
            stringRedisTemplate.opsForValue().set(stockKey(goods.getGoodsId()), String.valueOf(stockNum));
            result.put(goods.getGoodsId(), stockNum);
        }
        logger.info("[Stock-Warmup] batch synced {} goods to Redis", result.size());
        return result;
    }

    /**
     * 若 Redis 中已有该商品库存 Key，则在后台修改商品库存时同步刷新
     */
    public void syncStockIfPresent(Long goodsId, Integer stockNum) {
        if (goodsId == null || stockNum == null) {
            return;
        }
        String key = stockKey(goodsId);
        if (Boolean.TRUE.equals(stringRedisTemplate.hasKey(key))) {
            stringRedisTemplate.opsForValue().set(key, String.valueOf(stockNum));
            logger.info("[Stock-Sync] updated Redis key={} stockNum={}", key, stockNum);
        }
    }

    /**
     * 执行 Lua 脚本原子预扣 Redis 库存：
     * 1. 若库存未预热（返回 -2），自动从 MySQL 懒加载预热一次后再执行 Lua 扣减；
     * 2. 若库存不足（返回 -1），直接快速失败，不打到 MySQL；
     * 3. 扣减成功返回剩余库存（>= 0）。
     */
    public long preDeductStock(Long goodsId, int count) {
        String key = stockKey(goodsId);
        Long result = executeDeductLua(key, count);
        if (result != null && result == DEDUCT_KEY_NOT_INIT) {
            // 未预热的普通商品自动懒加载同步一次
            warmupGoodsStock(goodsId);
            result = executeDeductLua(key, count);
        }
        if (result == null || result < 0) {
            logger.info("[Stock-PreDeduct-Fail] goodsId={} count={} result={}", goodsId, count, result);
            TomatomallException.fail(ServiceResultEnum.SHOPPING_ITEM_COUNT_ERROR.getResult());
        }
        logger.info("[Stock-PreDeduct-OK] goodsId={} count={} remaining={}", goodsId, count, result);
        return result;
    }

    /**
     * 回滚单个商品的 Redis 预扣库存
     */
    public void rollbackStock(Long goodsId, int count) {
        if (goodsId == null || count <= 0) {
            return;
        }
        try {
            String key = stockKey(goodsId);
            Long remaining = stringRedisTemplate.execute(
                    stockRollbackScript,
                    Collections.singletonList(key),
                    String.valueOf(count)
            );
            logger.info("[Stock-Rollback] goodsId={} count={} remainingAfterRollback={}", goodsId, count, remaining);
        } catch (Exception ex) {
            logger.error("[Stock-Rollback-Error] goodsId={} count={}", goodsId, count, ex);
        }
    }

    /**
     * 批量回滚 Redis 预扣库存（下单异常或订单取消/关闭时调用）
     */
    public void rollbackBatch(List<StockNumDTO> stockNumDTOS) {
        if (CollectionUtils.isEmpty(stockNumDTOS)) {
            return;
        }
        for (StockNumDTO dto : stockNumDTOS) {
            rollbackStock(dto.getGoodsId(), dto.getGoodsCount());
        }
    }

    private Long executeDeductLua(String key, int count) {
        return stringRedisTemplate.execute(
                stockDeductScript,
                Collections.singletonList(key),
                String.valueOf(count)
        );
    }
}
