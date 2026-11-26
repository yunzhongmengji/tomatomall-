package com.tomatomall.order;

import org.apache.rocketmq.client.producer.SendResult;
import org.apache.rocketmq.spring.core.RocketMQTemplate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.messaging.Message;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.stereotype.Component;

/**
 * 订单超时关单延迟消息发送器
 */
@Component
public class OrderTimeoutProducer {

    private static final Logger logger = LoggerFactory.getLogger(OrderTimeoutProducer.class);
    private static final long SEND_TIMEOUT_MS = 3000L;

    private final OrderTimeoutProperties properties;

    @Autowired(required = false)
    private RocketMQTemplate rocketMQTemplate;

    public OrderTimeoutProducer(OrderTimeoutProperties properties) {
        this.properties = properties;
    }

    /**
     * 向 RocketMQ 发送延迟消息，消息体为 orderNo
     */
    public void sendOrderTimeoutDelayMessage(String orderNo) {
        if (!properties.isMqEnabled() || rocketMQTemplate == null) {
            logger.info("[Order-Timeout-MQ] MQ disabled or template unavailable, skip sending orderNo={} (rely on scheduled compensation)", orderNo);
            return;
        }
        try {
            Message<String> message = MessageBuilder.withPayload(orderNo).build();
            SendResult sendResult = rocketMQTemplate.syncSend(
                    properties.getTimeoutTopic(),
                    message,
                    SEND_TIMEOUT_MS,
                    properties.getTimeoutDelayLevel()
            );
            logger.info("[Order-Timeout-MQ] Sent delay message orderNo={} topic={} delayLevel={} msgId={}",
                    orderNo, properties.getTimeoutTopic(), properties.getTimeoutDelayLevel(),
                    sendResult == null ? null : sendResult.getMsgId());
        } catch (Exception ex) {
            // 发送失败不阻塞已落库订单，交由定时补偿任务兜底关单
            logger.error("[Order-Timeout-MQ] Failed to send delay message for orderNo={}, will rely on scheduled fallback", orderNo, ex);
        }
    }
}
