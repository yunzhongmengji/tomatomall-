package com.tomatomall.stock;

import com.tomatomall.api.mall.vo.TomatomallShoppingCartItemVO;
import com.tomatomall.cache.MultiLevelCacheService;
import com.tomatomall.common.Constants;
import com.tomatomall.common.TomatomallException;
import com.tomatomall.dao.*;
import com.tomatomall.entity.MallUser;
import com.tomatomall.entity.MallUserAddress;
import com.tomatomall.entity.TomatomallGoods;
import com.tomatomall.service.impl.TomatomallOrderServiceImpl;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Collections;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class OrderStockConcurrencyTest {

    @Test
    @SuppressWarnings("unchecked")
    void testOrderAntiDupBlocksDuplicateSubmitWithin3Seconds() {
        StringRedisTemplate redisTemplate = mock(StringRedisTemplate.class);
        ValueOperations<String, String> valueOps = mock(ValueOperations.class);
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        when(valueOps.setIfAbsent(anyString(), eq("1"), eq(3L), eq(TimeUnit.SECONDS)))
                .thenReturn(true)
                .thenReturn(false);

        OrderAntiDupService antiDupService = new OrderAntiDupService(redisTemplate);

        // Same user & same cart items (order-independent)
        assertEquals(
                antiDupService.buildAntiDupKey(10L, new Long[]{2L, 1L}),
                antiDupService.buildAntiDupKey(10L, new Long[]{1L, 2L})
        );

        assertDoesNotThrow(() -> antiDupService.checkAndLock(10L, new Long[]{1L, 2L}));
        assertThrows(TomatomallException.class, () -> antiDupService.checkAndLock(10L, new Long[]{2L, 1L}));
    }

    @Test
    @SuppressWarnings("unchecked")
    void testRedisStockPreDeductFastFailAndLazyWarmup() {
        StringRedisTemplate redisTemplate = mock(StringRedisTemplate.class);
        ValueOperations<String, String> valueOps = mock(ValueOperations.class);
        TomatomallGoodsMapper goodsMapper = mock(TomatomallGoodsMapper.class);
        when(redisTemplate.opsForValue()).thenReturn(valueOps);

        RedisStockService stockService = new RedisStockService(redisTemplate, goodsMapper);

        // Case 1: Insufficient stock (-1) -> fast fail without hitting MySQL
        when(redisTemplate.execute(any(RedisScript.class), eq(Collections.singletonList("stock:goods:10003")), eq("2")))
                .thenReturn(-1L);
        assertThrows(TomatomallException.class, () -> stockService.preDeductStock(10003L, 2));
        verify(goodsMapper, never()).selectByPrimaryKey(10003L);

        // Case 2: Not warmed up (-2) -> lazy warmup from MySQL -> retry succeeds
        TomatomallGoods goods = new TomatomallGoods();
        goods.setGoodsId(10004L);
        goods.setStockNum(50);
        when(goodsMapper.selectByPrimaryKey(10004L)).thenReturn(goods);
        when(redisTemplate.execute(any(RedisScript.class), eq(Collections.singletonList("stock:goods:10004")), eq("1")))
                .thenReturn(-2L)
                .thenReturn(49L);

        long remaining = stockService.preDeductStock(10004L, 1);
        assertEquals(49L, remaining);
        verify(valueOps).set("stock:goods:10004", "50");
    }

    @Test
    void testSaveOrderCompensatesRedisStockWhenMysqlOptimisticLockFails() {
        TomatomallOrderServiceImpl orderService = new TomatomallOrderServiceImpl();

        TomatomallOrderMapper orderMapper = mock(TomatomallOrderMapper.class);
        TomatomallOrderItemMapper orderItemMapper = mock(TomatomallOrderItemMapper.class);
        TomatomallShoppingCartItemMapper cartItemMapper = mock(TomatomallShoppingCartItemMapper.class);
        TomatomallGoodsMapper goodsMapper = mock(TomatomallGoodsMapper.class);
        TomatomallOrderAddressMapper orderAddressMapper = mock(TomatomallOrderAddressMapper.class);
        RedisStockService redisStockService = mock(RedisStockService.class);
        MultiLevelCacheService cacheService = mock(MultiLevelCacheService.class);

        ReflectionTestUtils.setField(orderService, "tomatomallOrderMapper", orderMapper);
        ReflectionTestUtils.setField(orderService, "tomatomallOrderItemMapper", orderItemMapper);
        ReflectionTestUtils.setField(orderService, "tomatomallShoppingCartItemMapper", cartItemMapper);
        ReflectionTestUtils.setField(orderService, "tomatomallGoodsMapper", goodsMapper);
        ReflectionTestUtils.setField(orderService, "tomatomallOrderAddressMapper", orderAddressMapper);
        ReflectionTestUtils.setField(orderService, "redisStockService", redisStockService);
        ReflectionTestUtils.setField(orderService, "multiLevelCacheService", cacheService);

        MallUser user = new MallUser();
        user.setUserId(100L);
        MallUserAddress address = new MallUserAddress();
        address.setUserId(100L);

        TomatomallShoppingCartItemVO item = new TomatomallShoppingCartItemVO();
        item.setCartItemId(1L);
        item.setGoodsId(10003L);
        item.setGoodsCount(2);
        item.setSellingPrice(99);

        TomatomallGoods goods = new TomatomallGoods();
        goods.setGoodsId(10003L);
        goods.setGoodsName("Designing Data-Intensive Applications");
        goods.setGoodsSellStatus((byte) Constants.SELL_STATUS_UP);
        goods.setStockNum(1);

        when(redisStockService.preDeductStock(10003L, 2)).thenReturn(8L);
        when(goodsMapper.selectByPrimaryKeys(Collections.singletonList(10003L)))
                .thenReturn(Collections.singletonList(goods));
        when(cartItemMapper.deleteBatch(Collections.singletonList(1L))).thenReturn(1);
        // Simulate MySQL optimistic lock failure (affectedRows = 0)
        when(goodsMapper.deductStockWithOptimisticLock(10003L, 2)).thenReturn(0);

        assertThrows(TomatomallException.class,
                () -> orderService.saveOrder(user, address, Collections.singletonList(item)));

        // Verify Redis stock compensation was invoked
        verify(redisStockService, times(1)).rollbackBatch(argThat(list ->
                list.size() == 1 && list.get(0).getGoodsId().equals(10003L) && list.get(0).getGoodsCount().equals(2)));
        verify(orderMapper, never()).insertSelective(any());
    }
}
