package com.tomatomall.service;

import com.tomatomall.api.mall.vo.TomatomallOrderDetailVO;
import com.tomatomall.api.mall.vo.TomatomallOrderItemVO;
import com.tomatomall.api.mall.vo.TomatomallShoppingCartItemVO;
import com.tomatomall.entity.MallUser;
import com.tomatomall.entity.MallUserAddress;
import com.tomatomall.entity.TomatomallOrder;
import com.tomatomall.util.PageQueryUtil;
import com.tomatomall.util.PageResult;

import java.util.List;

public interface TomatomallOrderService {
    /**
     * 获取订单详情
     *
     * @param orderId
     * @return
     */
    TomatomallOrderDetailVO getOrderDetailByOrderId(Long orderId);

    /**
     * 获取订单详情
     *
     * @param orderNo
     * @param userId
     * @return
     */
    TomatomallOrderDetailVO getOrderDetailByOrderNo(String orderNo, Long userId);

    /**
     * 我的订单列表
     *
     * @param pageUtil
     * @return
     */
    PageResult getMyOrders(PageQueryUtil pageUtil);

    /**
     * 手动取消订单
     *
     * @param orderNo
     * @param userId
     * @return
     */
    String cancelOrder(String orderNo, Long userId);

    /**
     * 确认收货
     *
     * @param orderNo
     * @param userId
     * @return
     */
    String finishOrder(String orderNo, Long userId);

    String paySuccess(String orderNo, int payType);

    String saveOrder(MallUser loginMallUser, MallUserAddress address, List<TomatomallShoppingCartItemVO> itemsForSave);

    /**
     * 后台分页
     *
     * @param pageUtil
     * @return
     */
    PageResult getTomatomallOrdersPage(PageQueryUtil pageUtil);

    /**
     * 订单信息修改
     *
     * @param tomatomallOrder
     * @return
     */
    String updateOrderInfo(TomatomallOrder tomatomallOrder);

    /**
     * 配货
     *
     * @param ids
     * @return
     */
    String checkDone(Long[] ids);

    /**
     * 出库
     *
     * @param ids
     * @return
     */
    String checkOut(Long[] ids);

    /**
     * 关闭订单
     *
     * @param ids
     * @return
     */
    String closeOrder(Long[] ids);

    List<TomatomallOrderItemVO> getOrderItems(Long orderId);
}
