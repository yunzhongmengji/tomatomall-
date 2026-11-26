package com.tomatomall.order;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Data
@Component
@ConfigurationProperties(prefix = "tomatomall.order")
public class OrderTimeoutProperties {

    private boolean mqEnabled = true;

    private String timeoutTopic = "tomatomall-order-timeout-topic";

    private String timeoutConsumerGroup = "tomatomall-order-timeout-consumer-group";

    /**
     * RocketMQ 4.x delay level: 4=30s (test), 14=10m, 15=20m, 16=30m
     */
    private int timeoutDelayLevel = 15;

    private int timeoutMinutes = 15;

    private long compensationIntervalMs = 300000L;

    private int timeoutScanBatchSize = 100;

    private long lockLeaseSeconds = 15L;
}
