package com.tomatomall.order;

import com.tomatomall.cache.MultiLevelCacheService;
import com.tomatomall.common.TomatomallOrderStatusEnum;
import com.tomatomall.dao.TomatomallGoodsMapper;
import com.tomatomall.dao.TomatomallOrderItemMapper;
import com.tomatomall.dao.TomatomallOrderMapper;
import com.tomatomall.entity.TomatomallOrder;
import com.tomatomall.entity.TomatomallOrderItem;
import com.tomatomall.entity.StockNumDTO;
import com.tomatomall.stock.RedisStockService;
import com.tomatomall.util.BeanUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;

import java.util.List;

/**
 * 订单超时幂等关单与库存释放核心服务（由 RocketMQ 消费者与定时补偿任务共同复用）
 */
@Service
public class OrderTimeoutCloseService {

    private static final Logger logger = LoggerFactory.getLogger(OrderTimeoutCloseService.class);

    private final OrderDistributedLockService orderDistributedLockService;
    private final TomatomallOrderMapper tomatomallOrderMapper;
    private final TomatomallOrderItemMapper tomatomallOrderItemMapper;
    private final TomatomallGoodsMapper tomatomallGoodsMapper;
    private final RedisStockService redisStockService;
    private final MultiLevelCacheService multiLevelCacheService;

    public OrderTimeoutCloseService(OrderDistributedLockService orderDistributedLockService,
                                    TomatomallOrderMapper tomatomallOrderMapper,
                                    TomatomallOrderItemMapper tomatomallOrderItemMapper,
                                    TomatomallGoodsMapper tomatomallGoodsMapper,
                                    RedisStockService redisStockService,
                                    MultiLevelCacheService multiLevelCacheService) {
        this.orderDistributedLockService = orderDistributedLockService;
        this.tomatomallOrderMapper = tomatomallOrderMapper;
        this.tomatomallOrderItemMapper = tomatomallOrderItemMapper;
        this.tomatomallGoodsMapper = tomatomallGoodsMapper;
        this.redisStockService = redisStockService;
        this.multiLevelCacheService = multiLevelCacheService;
    }

    /**
     * 对指定订单加分布式锁后执行状态机校验、幂等关单及 MySQL/Redis 库存回滚
     *
     * @param orderNo       订单号
     * @param triggerSource 触发来源（RocketMQ / ScheduledFallback）
     * @return 是否实际执行了超时关单
     */
    @Transactional(rollbackFor = Exception.class)
    public boolean closeTimeoutOrder(String orderNo, String triggerSource) {
        if (!StringUtils.hasText(orderNo)) {
            return false;
        }
        String lockToken = orderDistributedLockService.tryLock(orderNo);
        if (lockToken == null) {
            logger.info("[Order-Timeout-Close] Lock busy, skip orderNo={} source={}", orderNo, triggerSource);
            return false;
        }
        try {
            TomatomallOrder order = tomatomallOrderMapper.selectByOrderNo(orderNo);
            if (order == null) {
                logger.warn("[Order-Timeout-Close] Order not found, orderNo={} source={}", orderNo, triggerSource);
                return false;
            }
            // 状态机前置校验：仅当订单处于“待支付(0)”时才执行超时关单
            if (order.getOrderStatus().intValue() != TomatomallOrderStatusEnum.ORDER_PRE_PAY.getOrderStatus()) {
                logger.info("[Order-Timeout-Close] Order status={} is not PRE_PAY, skip orderNo={} source={}",
                        order.getOrderStatus(), orderNo, triggerSource);
                return false;
            }

            // SQL 层面幂等更新：WHERE order_no = ? AND order_status = 0
            int updated = tomatomallOrderMapper.closeOrderByOrderNoIfPrePay(
                    orderNo, TomatomallOrderStatusEnum.ORDER_CLOSED_BY_EXPIRED.getOrderStatus());
            if (updated < 1) {
                logger.info("[Order-Timeout-Close] Idempotent update affected 0 rows, skip orderNo={} source={}",
                        orderNo, triggerSource);
                return false;
            }

            // 同步释放 MySQL 库存与 Redis 库存，并失效商品详情多级缓存
            List<TomatomallOrderItem> orderItems = tomatomallOrderItemMapper.selectByOrderId(order.getOrderId());
            if (!CollectionUtils.isEmpty(orderItems)) {
                List<StockNumDTO> stockNumDTOS = BeanUtil.copyList(orderItems, StockNumDTO.class);
                tomatomallGoodsMapper.recoverStockNum(stockNumDTOS);
                redisStockService.rollbackBatch(stockNumDTOS);
                for (StockNumDTO dto : stockNumDTOS) {
                    multiLevelCacheService.evict(MultiLevelCacheService.GOODS_DETAIL_KEY_PREFIX + dto.getGoodsId());
                }
            }
            logger.info("[Order-Timeout-Close] Closed expired orderNo={} source={} restoredItems={}",
                    orderNo, triggerSource, orderItems == null ? 0 : orderItems.size());
            return true;
        } finally {
            orderDistributedLockService.unlock(orderNo, lockToken);
        }
    }
}
