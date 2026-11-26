package com.tomatomall.dao;

import com.tomatomall.entity.TomatomallOrderItem;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface TomatomallOrderItemMapper {
    int deleteByPrimaryKey(Long orderItemId);

    int insert(TomatomallOrderItem record);

    int insertSelective(TomatomallOrderItem record);

    TomatomallOrderItem selectByPrimaryKey(Long orderItemId);

    /**
     * 根据订单id获取订单项列表
     *
     * @param orderId
     * @return
     */
    List<TomatomallOrderItem> selectByOrderId(Long orderId);

    /**
     * 根据订单ids获取订单项列表
     *
     * @param orderIds
     * @return
     */
    List<TomatomallOrderItem> selectByOrderIds(@Param("orderIds") List<Long> orderIds);

    /**
     * 批量insert订单项数据
     *
     * @param orderItems
     * @return
     */
    int insertBatch(@Param("orderItems") List<TomatomallOrderItem> orderItems);

    int updateByPrimaryKeySelective(TomatomallOrderItem record);

    int updateByPrimaryKey(TomatomallOrderItem record);
}