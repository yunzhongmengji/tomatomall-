package com.tomatomall.service.impl;

import com.tomatomall.api.mall.vo.TomatomallOrderDetailVO;
import com.tomatomall.api.mall.vo.TomatomallOrderItemVO;
import com.tomatomall.api.mall.vo.TomatomallOrderListVO;
import com.tomatomall.api.mall.vo.TomatomallShoppingCartItemVO;
import com.tomatomall.cache.MultiLevelCacheService;
import com.tomatomall.common.*;
import com.tomatomall.dao.*;
import com.tomatomall.entity.*;
import com.tomatomall.order.OrderDistributedLockService;
import com.tomatomall.order.OrderTimeoutProducer;
import com.tomatomall.service.TomatomallOrderService;
import com.tomatomall.stock.RedisStockService;
import com.tomatomall.util.BeanUtil;
import com.tomatomall.util.NumberUtil;
import com.tomatomall.util.PageQueryUtil;
import com.tomatomall.util.PageResult;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;

import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Function;
import java.util.stream.Collectors;

import static java.util.stream.Collectors.groupingBy;

@Service
public class TomatomallOrderServiceImpl implements TomatomallOrderService {

    @Autowired
    private TomatomallOrderMapper tomatomallOrderMapper;
    @Autowired
    private TomatomallOrderItemMapper tomatomallOrderItemMapper;
    @Autowired
    private TomatomallShoppingCartItemMapper tomatomallShoppingCartItemMapper;
    @Autowired
    private TomatomallGoodsMapper tomatomallGoodsMapper;
    @Autowired
    private TomatomallOrderAddressMapper tomatomallOrderAddressMapper;
    @Autowired
    private RedisStockService redisStockService;
    @Autowired
    private MultiLevelCacheService multiLevelCacheService;
    @Autowired
    private OrderTimeoutProducer orderTimeoutProducer;
    @Autowired
    private OrderDistributedLockService orderDistributedLockService;

    @Override
    public TomatomallOrderDetailVO getOrderDetailByOrderId(Long orderId) {
        TomatomallOrder tomatomallOrder = tomatomallOrderMapper.selectByPrimaryKey(orderId);
        if (tomatomallOrder == null) {
            TomatomallException.fail(ServiceResultEnum.DATA_NOT_EXIST.getResult());
        }
        List<TomatomallOrderItem> orderItems = tomatomallOrderItemMapper.selectByOrderId(tomatomallOrder.getOrderId());
        //获取订单项数据
        if (!CollectionUtils.isEmpty(orderItems)) {
            List<TomatomallOrderItemVO> tomatomallOrderItemVOS = BeanUtil.copyList(orderItems, TomatomallOrderItemVO.class);
            TomatomallOrderDetailVO tomatomallOrderDetailVO = new TomatomallOrderDetailVO();
            BeanUtil.copyProperties(tomatomallOrder, tomatomallOrderDetailVO);
            tomatomallOrderDetailVO.setOrderStatusString(TomatomallOrderStatusEnum.getTomatomallOrderStatusEnumByStatus(tomatomallOrderDetailVO.getOrderStatus()).getName());
            tomatomallOrderDetailVO.setPayTypeString(PayTypeEnum.getPayTypeEnumByType(tomatomallOrderDetailVO.getPayType()).getName());
            tomatomallOrderDetailVO.setTomatomallOrderItemVOS(tomatomallOrderItemVOS);
            return tomatomallOrderDetailVO;
        } else {
            TomatomallException.fail(ServiceResultEnum.ORDER_ITEM_NULL_ERROR.getResult());
            return null;
        }
    }

    @Override
    public TomatomallOrderDetailVO getOrderDetailByOrderNo(String orderNo, Long userId) {
        TomatomallOrder tomatomallOrder = tomatomallOrderMapper.selectByOrderNo(orderNo);
        if (tomatomallOrder == null) {
            TomatomallException.fail(ServiceResultEnum.DATA_NOT_EXIST.getResult());
        }
        if (!userId.equals(tomatomallOrder.getUserId())) {
            TomatomallException.fail(ServiceResultEnum.REQUEST_FORBIDEN_ERROR.getResult());
        }
        List<TomatomallOrderItem> orderItems = tomatomallOrderItemMapper.selectByOrderId(tomatomallOrder.getOrderId());
        //获取订单项数据
        if (CollectionUtils.isEmpty(orderItems)) {
            TomatomallException.fail(ServiceResultEnum.ORDER_ITEM_NOT_EXIST_ERROR.getResult());
        }
        List<TomatomallOrderItemVO> tomatomallOrderItemVOS = BeanUtil.copyList(orderItems, TomatomallOrderItemVO.class);
        TomatomallOrderDetailVO tomatomallOrderDetailVO = new TomatomallOrderDetailVO();
        BeanUtil.copyProperties(tomatomallOrder, tomatomallOrderDetailVO);
        tomatomallOrderDetailVO.setOrderStatusString(TomatomallOrderStatusEnum.getTomatomallOrderStatusEnumByStatus(tomatomallOrderDetailVO.getOrderStatus()).getName());
        tomatomallOrderDetailVO.setPayTypeString(PayTypeEnum.getPayTypeEnumByType(tomatomallOrderDetailVO.getPayType()).getName());
        tomatomallOrderDetailVO.setTomatomallOrderItemVOS(tomatomallOrderItemVOS);
        return tomatomallOrderDetailVO;
    }


    @Override
    public PageResult getMyOrders(PageQueryUtil pageUtil) {
        int total = tomatomallOrderMapper.getTotalTomatomallOrders(pageUtil);
        List<TomatomallOrder> tomatomallOrders = tomatomallOrderMapper.findTomatomallOrderList(pageUtil);
        List<TomatomallOrderListVO> orderListVOS = new ArrayList<>();
        if (total > 0) {
            //数据转换 将实体类转成vo
            orderListVOS = BeanUtil.copyList(tomatomallOrders, TomatomallOrderListVO.class);
            //设置订单状态中文显示值
            for (TomatomallOrderListVO tomatomallOrderListVO : orderListVOS) {
                tomatomallOrderListVO.setOrderStatusString(TomatomallOrderStatusEnum.getTomatomallOrderStatusEnumByStatus(tomatomallOrderListVO.getOrderStatus()).getName());
            }
            List<Long> orderIds = tomatomallOrders.stream().map(TomatomallOrder::getOrderId).collect(Collectors.toList());
            if (!CollectionUtils.isEmpty(orderIds)) {
                List<TomatomallOrderItem> orderItems = tomatomallOrderItemMapper.selectByOrderIds(orderIds);
                Map<Long, List<TomatomallOrderItem>> itemByOrderIdMap = orderItems.stream().collect(groupingBy(TomatomallOrderItem::getOrderId));
                for (TomatomallOrderListVO tomatomallOrderListVO : orderListVOS) {
                    //封装每个订单列表对象的订单项数据
                    if (itemByOrderIdMap.containsKey(tomatomallOrderListVO.getOrderId())) {
                        List<TomatomallOrderItem> orderItemListTemp = itemByOrderIdMap.get(tomatomallOrderListVO.getOrderId());
                        //将TomatomallOrderItem对象列表转换成TomatomallOrderItemVO对象列表
                        List<TomatomallOrderItemVO> tomatomallOrderItemVOS = BeanUtil.copyList(orderItemListTemp, TomatomallOrderItemVO.class);
                        tomatomallOrderListVO.setTomatomallOrderItemVOS(tomatomallOrderItemVOS);
                    }
                }
            }
        }
        PageResult pageResult = new PageResult(orderListVOS, total, pageUtil.getLimit(), pageUtil.getPage());
        return pageResult;
    }

    @Override
    @Transactional
    public String cancelOrder(String orderNo, Long userId) {
        TomatomallOrder tomatomallOrder = tomatomallOrderMapper.selectByOrderNo(orderNo);
        if (tomatomallOrder != null) {
            //验证是否是当前userId下的订单，否则报错
            if (!userId.equals(tomatomallOrder.getUserId())) {
                TomatomallException.fail(ServiceResultEnum.NO_PERMISSION_ERROR.getResult());
            }
            //订单状态判断
            if (tomatomallOrder.getOrderStatus().intValue() == TomatomallOrderStatusEnum.ORDER_SUCCESS.getOrderStatus()
                    || tomatomallOrder.getOrderStatus().intValue() == TomatomallOrderStatusEnum.ORDER_CLOSED_BY_MALLUSER.getOrderStatus()
                    || tomatomallOrder.getOrderStatus().intValue() == TomatomallOrderStatusEnum.ORDER_CLOSED_BY_EXPIRED.getOrderStatus()
                    || tomatomallOrder.getOrderStatus().intValue() == TomatomallOrderStatusEnum.ORDER_CLOSED_BY_JUDGE.getOrderStatus()) {
                return ServiceResultEnum.ORDER_STATUS_ERROR.getResult();
            }
            //修改订单状态&&恢复库存
            if (tomatomallOrderMapper.closeOrder(Collections.singletonList(tomatomallOrder.getOrderId()), TomatomallOrderStatusEnum.ORDER_CLOSED_BY_MALLUSER.getOrderStatus()) > 0 && recoverStockNum(Collections.singletonList(tomatomallOrder.getOrderId()))) {
                return ServiceResultEnum.SUCCESS.getResult();
            } else {
                return ServiceResultEnum.DB_ERROR.getResult();
            }
        }
        return ServiceResultEnum.ORDER_NOT_EXIST_ERROR.getResult();
    }

    @Override
    public String finishOrder(String orderNo, Long userId) {
        TomatomallOrder tomatomallOrder = tomatomallOrderMapper.selectByOrderNo(orderNo);
        if (tomatomallOrder != null) {
            //验证是否是当前userId下的订单，否则报错
            if (!userId.equals(tomatomallOrder.getUserId())) {
                return ServiceResultEnum.NO_PERMISSION_ERROR.getResult();
            }
            //订单状态判断 非出库状态下不进行修改操作
            if (tomatomallOrder.getOrderStatus().intValue() != TomatomallOrderStatusEnum.ORDER_EXPRESS.getOrderStatus()) {
                return ServiceResultEnum.ORDER_STATUS_ERROR.getResult();
            }
            tomatomallOrder.setOrderStatus((byte) TomatomallOrderStatusEnum.ORDER_SUCCESS.getOrderStatus());
            tomatomallOrder.setUpdateTime(new Date());
            if (tomatomallOrderMapper.updateByPrimaryKeySelective(tomatomallOrder) > 0) {
                return ServiceResultEnum.SUCCESS.getResult();
            } else {
                return ServiceResultEnum.DB_ERROR.getResult();
            }
        }
        return ServiceResultEnum.ORDER_NOT_EXIST_ERROR.getResult();
    }

    @Override
    public String paySuccess(String orderNo, int payType) {
        String lockToken = orderDistributedLockService.tryLock(orderNo);
        if (lockToken == null) {
            return ServiceResultEnum.OPERATE_ERROR.getResult();
        }
        try {
            TomatomallOrder tomatomallOrder = tomatomallOrderMapper.selectByOrderNo(orderNo);
            if (tomatomallOrder != null) {
                //订单状态判断 非待支付状态下不进行修改操作
                if (tomatomallOrder.getOrderStatus().intValue() != TomatomallOrderStatusEnum.ORDER_PRE_PAY.getOrderStatus()) {
                    return ServiceResultEnum.ORDER_STATUS_ERROR.getResult();
                }
                tomatomallOrder.setOrderStatus((byte) TomatomallOrderStatusEnum.ORDER_PAID.getOrderStatus());
                tomatomallOrder.setPayType((byte) payType);
                tomatomallOrder.setPayStatus((byte) PayStatusEnum.PAY_SUCCESS.getPayStatus());
                tomatomallOrder.setPayTime(new Date());
                tomatomallOrder.setUpdateTime(new Date());
                if (tomatomallOrderMapper.updateByPrimaryKeySelective(tomatomallOrder) > 0) {
                    return ServiceResultEnum.SUCCESS.getResult();
                } else {
                    return ServiceResultEnum.DB_ERROR.getResult();
                }
            }
            return ServiceResultEnum.ORDER_NOT_EXIST_ERROR.getResult();
        } finally {
            orderDistributedLockService.unlock(orderNo, lockToken);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public String saveOrder(MallUser loginMallUser, MallUserAddress address, List<TomatomallShoppingCartItemVO> myShoppingCartItems) {
        if (CollectionUtils.isEmpty(myShoppingCartItems)) {
            TomatomallException.fail(ServiceResultEnum.SHOPPING_ITEM_ERROR.getResult());
        }
        List<Long> itemIdList = myShoppingCartItems.stream().map(TomatomallShoppingCartItemVO::getCartItemId).collect(Collectors.toList());
        List<Long> goodsIds = myShoppingCartItems.stream().map(TomatomallShoppingCartItemVO::getGoodsId).collect(Collectors.toList());

        // 1. Redis + Lua 原子预扣库存（库存不足直接快速失败，不打到 MySQL）
        List<StockNumDTO> preDeductedItems = new ArrayList<>();
        try {
            for (TomatomallShoppingCartItemVO cartItem : myShoppingCartItems) {
                redisStockService.preDeductStock(cartItem.getGoodsId(), cartItem.getGoodsCount());
                StockNumDTO dto = new StockNumDTO();
                dto.setGoodsId(cartItem.getGoodsId());
                dto.setGoodsCount(cartItem.getGoodsCount());
                preDeductedItems.add(dto);
            }
        } catch (RuntimeException ex) {
            // 若多商品订单中途某商品预扣失败，立即回滚前面已预扣的 Redis 库存
            redisStockService.rollbackBatch(preDeductedItems);
            throw ex;
        }

        // 注册事务回滚补偿：保证任意异常或事务提交失败时，Redis 预扣库存仅回滚一次
        AtomicBoolean redisRolledBack = new AtomicBoolean(false);
        Runnable compensateRedisStock = () -> {
            if (redisRolledBack.compareAndSet(false, true)) {
                redisStockService.rollbackBatch(preDeductedItems);
            }
        };
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCompletion(int status) {
                    if (status != TransactionSynchronization.STATUS_COMMITTED) {
                        compensateRedisStock.run();
                    }
                }
            });
        }

        try {
            List<TomatomallGoods> tomatomallGoods = tomatomallGoodsMapper.selectByPrimaryKeys(goodsIds);
            // 2. 校验商品存在性与上架状态
            List<TomatomallGoods> goodsListNotSelling = tomatomallGoods.stream()
                    .filter(tomatomallGoodsTemp -> tomatomallGoodsTemp.getGoodsSellStatus() != Constants.SELL_STATUS_UP)
                    .collect(Collectors.toList());
            if (!CollectionUtils.isEmpty(goodsListNotSelling)) {
                TomatomallException.fail(goodsListNotSelling.get(0).getGoodsName() + "已下架，无法生成订单");
            }
            Map<Long, TomatomallGoods> tomatomallGoodsMap = tomatomallGoods.stream()
                    .collect(Collectors.toMap(TomatomallGoods::getGoodsId, Function.identity(), (entity1, entity2) -> entity1));
            for (TomatomallShoppingCartItemVO shoppingCartItemVO : myShoppingCartItems) {
                if (!tomatomallGoodsMap.containsKey(shoppingCartItemVO.getGoodsId())) {
                    TomatomallException.fail(ServiceResultEnum.SHOPPING_ITEM_ERROR.getResult());
                }
            }

            // 3. 删除购物项
            if (tomatomallShoppingCartItemMapper.deleteBatch(itemIdList) <= 0) {
                TomatomallException.fail(ServiceResultEnum.DB_ERROR.getResult());
            }

            // 4. MySQL 乐观锁兜底扣减库存（逐件校验 affectedRows，杜绝批量语句漏判超卖）
            for (StockNumDTO dto : preDeductedItems) {
                int updated = tomatomallGoodsMapper.deductStockWithOptimisticLock(dto.getGoodsId(), dto.getGoodsCount());
                if (updated < 1) {
                    TomatomallException.fail(ServiceResultEnum.SHOPPING_ITEM_COUNT_ERROR.getResult());
                }
            }

            // 5. 创建订单、订单项及收货地址快照
            String orderNo = NumberUtil.genOrderNo();
            int priceTotal = 0;
            for (TomatomallShoppingCartItemVO tomatomallShoppingCartItemVO : myShoppingCartItems) {
                priceTotal += tomatomallShoppingCartItemVO.getGoodsCount() * tomatomallShoppingCartItemVO.getSellingPrice();
            }
            if (priceTotal < 1) {
                TomatomallException.fail(ServiceResultEnum.ORDER_PRICE_ERROR.getResult());
            }

            TomatomallOrder tomatomallOrder = new TomatomallOrder();
            tomatomallOrder.setOrderNo(orderNo);
            tomatomallOrder.setUserId(loginMallUser.getUserId());
            tomatomallOrder.setTotalPrice(priceTotal);
            tomatomallOrder.setExtraInfo("");
            if (tomatomallOrderMapper.insertSelective(tomatomallOrder) <= 0) {
                TomatomallException.fail(ServiceResultEnum.DB_ERROR.getResult());
            }

            TomatomallOrderAddress tomatomallOrderAddress = new TomatomallOrderAddress();
            BeanUtil.copyProperties(address, tomatomallOrderAddress);
            tomatomallOrderAddress.setOrderId(tomatomallOrder.getOrderId());

            List<TomatomallOrderItem> tomatomallOrderItems = new ArrayList<>();
            for (TomatomallShoppingCartItemVO tomatomallShoppingCartItemVO : myShoppingCartItems) {
                TomatomallOrderItem tomatomallOrderItem = new TomatomallOrderItem();
                BeanUtil.copyProperties(tomatomallShoppingCartItemVO, tomatomallOrderItem);
                tomatomallOrderItem.setOrderId(tomatomallOrder.getOrderId());
                tomatomallOrderItems.add(tomatomallOrderItem);
            }

            if (tomatomallOrderItemMapper.insertBatch(tomatomallOrderItems) > 0
                    && tomatomallOrderAddressMapper.insertSelective(tomatomallOrderAddress) > 0) {
                // 下单成功后失效商品详情多级缓存，保持库存展示最新
                for (Long goodsId : goodsIds) {
                    multiLevelCacheService.evict(MultiLevelCacheService.GOODS_DETAIL_KEY_PREFIX + goodsId);
                }
                // 事务提交后发送 RocketMQ 延迟消息，超时未支付自动关单
                if (TransactionSynchronizationManager.isSynchronizationActive()) {
                    TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                        @Override
                        public void afterCommit() {
                            orderTimeoutProducer.sendOrderTimeoutDelayMessage(orderNo);
                        }
                    });
                } else {
                    orderTimeoutProducer.sendOrderTimeoutDelayMessage(orderNo);
                }
                return orderNo;
            }
            TomatomallException.fail(ServiceResultEnum.ORDER_PRICE_ERROR.getResult());
            return ServiceResultEnum.ORDER_PRICE_ERROR.getResult();
        } catch (RuntimeException ex) {
            // 数据库更新失败或下单异常，执行补偿回滚 Redis 预扣库存
            compensateRedisStock.run();
            throw ex;
        }
    }


    @Override
    public PageResult getTomatomallOrdersPage(PageQueryUtil pageUtil) {
        List<TomatomallOrder> tomatomallOrders = tomatomallOrderMapper.findTomatomallOrderList(pageUtil);
        int total = tomatomallOrderMapper.getTotalTomatomallOrders(pageUtil);
        PageResult pageResult = new PageResult(tomatomallOrders, total, pageUtil.getLimit(), pageUtil.getPage());
        return pageResult;
    }

    @Override
    @Transactional
    public String updateOrderInfo(TomatomallOrder tomatomallOrder) {
        TomatomallOrder temp = tomatomallOrderMapper.selectByPrimaryKey(tomatomallOrder.getOrderId());
        //不为空且orderStatus>=0且状态为出库之前可以修改部分信息
        if (temp != null && temp.getOrderStatus() >= 0 && temp.getOrderStatus() < 3) {
            temp.setTotalPrice(tomatomallOrder.getTotalPrice());
            temp.setUpdateTime(new Date());
            if (tomatomallOrderMapper.updateByPrimaryKeySelective(temp) > 0) {
                return ServiceResultEnum.SUCCESS.getResult();
            }
            return ServiceResultEnum.DB_ERROR.getResult();
        }
        return ServiceResultEnum.DATA_NOT_EXIST.getResult();
    }

    @Override
    @Transactional
    public String checkDone(Long[] ids) {
        //查询所有的订单 判断状态 修改状态和更新时间
        List<TomatomallOrder> orders = tomatomallOrderMapper.selectByPrimaryKeys(Arrays.asList(ids));
        String errorOrderNos = "";
        if (!CollectionUtils.isEmpty(orders)) {
            for (TomatomallOrder tomatomallOrder : orders) {
                if (tomatomallOrder.getIsDeleted() == 1) {
                    errorOrderNos += tomatomallOrder.getOrderNo() + " ";
                    continue;
                }
                if (tomatomallOrder.getOrderStatus() != 1) {
                    errorOrderNos += tomatomallOrder.getOrderNo() + " ";
                }
            }
            if (!StringUtils.hasText(errorOrderNos)) {
                //订单状态正常 可以执行配货完成操作 修改订单状态和更新时间
                if (tomatomallOrderMapper.checkDone(Arrays.asList(ids)) > 0) {
                    return ServiceResultEnum.SUCCESS.getResult();
                } else {
                    return ServiceResultEnum.DB_ERROR.getResult();
                }
            } else {
                //订单此时不可执行出库操作
                if (errorOrderNos.length() > 0 && errorOrderNos.length() < 100) {
                    return errorOrderNos + "订单的状态不是支付成功无法执行出库操作";
                } else {
                    return "你选择了太多状态不是支付成功的订单，无法执行配货完成操作";
                }
            }
        }
        //未查询到数据 返回错误提示
        return ServiceResultEnum.DATA_NOT_EXIST.getResult();
    }

    @Override
    @Transactional
    public String checkOut(Long[] ids) {
        //查询所有的订单 判断状态 修改状态和更新时间
        List<TomatomallOrder> orders = tomatomallOrderMapper.selectByPrimaryKeys(Arrays.asList(ids));
        String errorOrderNos = "";
        if (!CollectionUtils.isEmpty(orders)) {
            for (TomatomallOrder tomatomallOrder : orders) {
                if (tomatomallOrder.getIsDeleted() == 1) {
                    errorOrderNos += tomatomallOrder.getOrderNo() + " ";
                    continue;
                }
                if (tomatomallOrder.getOrderStatus() != 1 && tomatomallOrder.getOrderStatus() != 2) {
                    errorOrderNos += tomatomallOrder.getOrderNo() + " ";
                }
            }
            if (!StringUtils.hasText(errorOrderNos)) {
                //订单状态正常 可以执行出库操作 修改订单状态和更新时间
                if (tomatomallOrderMapper.checkOut(Arrays.asList(ids)) > 0) {
                    return ServiceResultEnum.SUCCESS.getResult();
                } else {
                    return ServiceResultEnum.DB_ERROR.getResult();
                }
            } else {
                //订单此时不可执行出库操作
                if (errorOrderNos.length() > 0 && errorOrderNos.length() < 100) {
                    return errorOrderNos + "订单的状态不是支付成功或配货完成无法执行出库操作";
                } else {
                    return "你选择了太多状态不是支付成功或配货完成的订单，无法执行出库操作";
                }
            }
        }
        //未查询到数据 返回错误提示
        return ServiceResultEnum.DATA_NOT_EXIST.getResult();
    }

    @Override
    @Transactional
    public String closeOrder(Long[] ids) {
        //查询所有的订单 判断状态 修改状态和更新时间
        List<TomatomallOrder> orders = tomatomallOrderMapper.selectByPrimaryKeys(Arrays.asList(ids));
        String errorOrderNos = "";
        if (!CollectionUtils.isEmpty(orders)) {
            for (TomatomallOrder tomatomallOrder : orders) {
                // isDeleted=1 一定为已关闭订单
                if (tomatomallOrder.getIsDeleted() == 1) {
                    errorOrderNos += tomatomallOrder.getOrderNo() + " ";
                    continue;
                }
                //已关闭或者已完成无法关闭订单
                if (tomatomallOrder.getOrderStatus() == 4 || tomatomallOrder.getOrderStatus() < 0) {
                    errorOrderNos += tomatomallOrder.getOrderNo() + " ";
                }
            }
            if (!StringUtils.hasText(errorOrderNos)) {
                //订单状态正常 可以执行关闭操作 修改订单状态和更新时间&&恢复库存
                if (tomatomallOrderMapper.closeOrder(Arrays.asList(ids), TomatomallOrderStatusEnum.ORDER_CLOSED_BY_JUDGE.getOrderStatus()) > 0 && recoverStockNum(Arrays.asList(ids))) {
                    return ServiceResultEnum.SUCCESS.getResult();
                } else {
                    return ServiceResultEnum.DB_ERROR.getResult();
                }
            } else {
                //订单此时不可执行关闭操作
                if (errorOrderNos.length() > 0 && errorOrderNos.length() < 100) {
                    return errorOrderNos + "订单不能执行关闭操作";
                } else {
                    return "你选择的订单不能执行关闭操作";
                }
            }
        }
        //未查询到数据 返回错误提示
        return ServiceResultEnum.DATA_NOT_EXIST.getResult();
    }

    @Override
    public List<TomatomallOrderItemVO> getOrderItems(Long orderId) {
        TomatomallOrder tomatomallOrder = tomatomallOrderMapper.selectByPrimaryKey(orderId);
        if (tomatomallOrder != null) {
            List<TomatomallOrderItem> orderItems = tomatomallOrderItemMapper.selectByOrderId(tomatomallOrder.getOrderId());
            //获取订单项数据
            if (!CollectionUtils.isEmpty(orderItems)) {
                List<TomatomallOrderItemVO> tomatomallOrderItemVOS = BeanUtil.copyList(orderItems, TomatomallOrderItemVO.class);
                return tomatomallOrderItemVOS;
            }
        }
        return null;
    }

    /**
     * 恢复库存
     *
     * @param orderIds
     * @return
     */
    public Boolean recoverStockNum(List<Long> orderIds) {
        //查询对应的订单项
        List<TomatomallOrderItem> tomatomallOrderItems = tomatomallOrderItemMapper.selectByOrderIds(orderIds);
        //获取对应的商品id和商品数量并赋值到StockNumDTO对象中
        List<StockNumDTO> stockNumDTOS = BeanUtil.copyList(tomatomallOrderItems, StockNumDTO.class);
        //执行恢复库存的操作
        int updateStockNumResult = tomatomallGoodsMapper.recoverStockNum(stockNumDTOS);
        if (updateStockNumResult < 1) {
            TomatomallException.fail(ServiceResultEnum.CLOSE_ORDER_ERROR.getResult());
            return false;
        } else {
            // 同步回补 Redis 库存并失效商品详情缓存
            redisStockService.rollbackBatch(stockNumDTOS);
            for (StockNumDTO dto : stockNumDTOS) {
                multiLevelCacheService.evict(MultiLevelCacheService.GOODS_DETAIL_KEY_PREFIX + dto.getGoodsId());
            }
            return true;
        }
    }
}
