package com.tomatomall.order;

import org.apache.rocketmq.spring.annotation.RocketMQMessageListener;
import org.apache.rocketmq.spring.core.RocketMQListener;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * RocketMQ 订单超时延迟消息消费者
 */
@Component
@ConditionalOnProperty(prefix = "tomatomall.order", name = "mq-enabled", havingValue = "true", matchIfMissing = true)
@RocketMQMessageListener(
        topic = "${tomatomall.order.timeout-topic}",
        consumerGroup = "${tomatomall.order.timeout-consumer-group}"
)
public class OrderTimeoutConsumer implements RocketMQListener<String> {

    private static final Logger logger = LoggerFactory.getLogger(OrderTimeoutConsumer.class);

    private final OrderTimeoutCloseService orderTimeoutCloseService;

    public OrderTimeoutConsumer(OrderTimeoutCloseService orderTimeoutCloseService) {
        this.orderTimeoutCloseService = orderTimeoutCloseService;
    }

    @Override
    public void onMessage(String orderNo) {
        logger.info("[Order-Timeout-Consumer] Received timeout check message for orderNo={}", orderNo);
        orderTimeoutCloseService.closeTimeoutOrder(orderNo, "RocketMQ");
    }
}
