package com.tomatomall.order;

import com.tomatomall.dao.TomatomallOrderMapper;
import com.tomatomall.entity.TomatomallOrder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;

import java.util.Date;
import java.util.List;

/**
 * 超时未支付订单定时补偿任务（默认每 5 分钟扫描一次超过 15 分钟仍处于待支付状态的订单，防止 MQ 消息丢失）
 */
@Component
public class OrderTimeoutCompensationJob {

    private static final Logger logger = LoggerFactory.getLogger(OrderTimeoutCompensationJob.class);

    private final TomatomallOrderMapper tomatomallOrderMapper;
    private final OrderTimeoutCloseService orderTimeoutCloseService;
    private final OrderTimeoutProperties properties;

    public OrderTimeoutCompensationJob(TomatomallOrderMapper tomatomallOrderMapper,
                                       OrderTimeoutCloseService orderTimeoutCloseService,
                                       OrderTimeoutProperties properties) {
        this.tomatomallOrderMapper = tomatomallOrderMapper;
        this.orderTimeoutCloseService = orderTimeoutCloseService;
        this.properties = properties;
    }

    @Scheduled(fixedDelayString = "${tomatomall.order.compensation-interval-ms:300000}")
    public void scanAndCloseExpiredOrders() {
        Date expireBefore = new Date(System.currentTimeMillis() - properties.getTimeoutMinutes() * 60_000L);
        List<TomatomallOrder> expiredOrders = tomatomallOrderMapper.selectTimeoutPrePayOrders(
                expireBefore, properties.getTimeoutScanBatchSize());
        if (CollectionUtils.isEmpty(expiredOrders)) {
            return;
        }
        logger.info("[Order-Timeout-Compensation] Found {} expired pre-pay orders before {}",
                expiredOrders.size(), expireBefore);
        int closedCount = 0;
        for (TomatomallOrder order : expiredOrders) {
            try {
                if (orderTimeoutCloseService.closeTimeoutOrder(order.getOrderNo(), "ScheduledFallback")) {
                    closedCount++;
                }
            } catch (Exception ex) {
                logger.error("[Order-Timeout-Compensation] Error closing orderNo={}", order.getOrderNo(), ex);
            }
        }
        logger.info("[Order-Timeout-Compensation] Compensation scan finished, closed {} orders", closedCount);
    }
}
