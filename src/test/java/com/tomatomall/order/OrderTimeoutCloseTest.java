package com.tomatomall.order;

import com.tomatomall.cache.MultiLevelCacheService;
import com.tomatomall.common.TomatomallOrderStatusEnum;
import com.tomatomall.dao.TomatomallGoodsMapper;
import com.tomatomall.dao.TomatomallOrderItemMapper;
import com.tomatomall.dao.TomatomallOrderMapper;
import com.tomatomall.entity.TomatomallOrder;
import com.tomatomall.entity.TomatomallOrderItem;
import com.tomatomall.stock.RedisStockService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.Date;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class OrderTimeoutCloseTest {

    private OrderDistributedLockService lockService;
    private TomatomallOrderMapper orderMapper;
    private TomatomallOrderItemMapper orderItemMapper;
    private TomatomallGoodsMapper goodsMapper;
    private RedisStockService redisStockService;
    private MultiLevelCacheService cacheService;
    private OrderTimeoutCloseService closeService;

    @BeforeEach
    void setUp() {
        lockService = mock(OrderDistributedLockService.class);
        orderMapper = mock(TomatomallOrderMapper.class);
        orderItemMapper = mock(TomatomallOrderItemMapper.class);
        goodsMapper = mock(TomatomallGoodsMapper.class);
        redisStockService = mock(RedisStockService.class);
        cacheService = mock(MultiLevelCacheService.class);
        closeService = new OrderTimeoutCloseService(
                lockService, orderMapper, orderItemMapper, goodsMapper, redisStockService, cacheService);
    }

    @Test
    void testCloseTimeoutOrderReleasesMysqlAndRedisStock() {
        String orderNo = "202611260001";
        TomatomallOrder order = new TomatomallOrder();
        order.setOrderId(10L);
        order.setOrderNo(orderNo);
        order.setOrderStatus((byte) TomatomallOrderStatusEnum.ORDER_PRE_PAY.getOrderStatus());

        TomatomallOrderItem item = new TomatomallOrderItem();
        item.setGoodsId(10003L);
        item.setGoodsCount(2);

        when(lockService.tryLock(orderNo)).thenReturn("lock-token-1");
        when(orderMapper.selectByOrderNo(orderNo)).thenReturn(order);
        when(orderMapper.closeOrderByOrderNoIfPrePay(orderNo, TomatomallOrderStatusEnum.ORDER_CLOSED_BY_EXPIRED.getOrderStatus()))
                .thenReturn(1);
        when(orderItemMapper.selectByOrderId(10L)).thenReturn(Collections.singletonList(item));
        when(goodsMapper.recoverStockNum(anyList())).thenReturn(1);

        boolean closed = closeService.closeTimeoutOrder(orderNo, "RocketMQ");

        assertTrue(closed);
        verify(goodsMapper, times(1)).recoverStockNum(anyList());
        verify(redisStockService, times(1)).rollbackBatch(anyList());
        verify(cacheService, times(1)).evict(MultiLevelCacheService.GOODS_DETAIL_KEY_PREFIX + 10003L);
        verify(lockService, times(1)).unlock(orderNo, "lock-token-1");
    }

    @Test
    void testCloseTimeoutOrderSkipsAlreadyPaidOrder() {
        String orderNo = "202611260002";
        TomatomallOrder order = new TomatomallOrder();
        order.setOrderId(11L);
        order.setOrderNo(orderNo);
        order.setOrderStatus((byte) TomatomallOrderStatusEnum.ORDER_PAID.getOrderStatus());

        when(lockService.tryLock(orderNo)).thenReturn("lock-token-2");
        when(orderMapper.selectByOrderNo(orderNo)).thenReturn(order);

        boolean closed = closeService.closeTimeoutOrder(orderNo, "RocketMQ");

        assertFalse(closed);
        verify(orderMapper, never()).closeOrderByOrderNoIfPrePay(anyString(), anyInt());
        verify(goodsMapper, never()).recoverStockNum(anyList());
        verify(redisStockService, never()).rollbackBatch(anyList());
        verify(lockService, times(1)).unlock(orderNo, "lock-token-2");
    }

    @Test
    void testCloseTimeoutOrderSkipsWhenLockBusy() {
        String orderNo = "202611260003";
        when(lockService.tryLock(orderNo)).thenReturn(null);

        boolean closed = closeService.closeTimeoutOrder(orderNo, "ScheduledFallback");

        assertFalse(closed);
        verify(orderMapper, never()).selectByOrderNo(anyString());
        verify(lockService, never()).unlock(anyString(), anyString());
    }

    @Test
    void testScheduledCompensationScansAndDelegates() {
        OrderTimeoutProperties props = new OrderTimeoutProperties();
        props.setTimeoutMinutes(15);
        props.setTimeoutScanBatchSize(50);

        TomatomallOrder expired = new TomatomallOrder();
        expired.setOrderId(12L);
        expired.setOrderNo("202611260004");
        expired.setOrderStatus((byte) 0);

        OrderTimeoutCloseService mockCloseService = mock(OrderTimeoutCloseService.class);
        when(orderMapper.selectTimeoutPrePayOrders(any(Date.class), eq(50)))
                .thenReturn(Collections.singletonList(expired));
        when(mockCloseService.closeTimeoutOrder("202611260004", "ScheduledFallback")).thenReturn(true);

        OrderTimeoutCompensationJob job = new OrderTimeoutCompensationJob(orderMapper, mockCloseService, props);
        job.scanAndCloseExpiredOrders();

        verify(mockCloseService, times(1)).closeTimeoutOrder("202611260004", "ScheduledFallback");
    }
}
