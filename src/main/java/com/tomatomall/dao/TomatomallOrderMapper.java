package com.tomatomall.dao;

import com.tomatomall.entity.TomatomallOrder;
import com.tomatomall.util.PageQueryUtil;
import org.apache.ibatis.annotations.Param;

import java.util.Date;
import java.util.List;

public interface TomatomallOrderMapper {
    int deleteByPrimaryKey(Long orderId);

    int insert(TomatomallOrder record);

    int insertSelective(TomatomallOrder record);

    TomatomallOrder selectByPrimaryKey(Long orderId);

    TomatomallOrder selectByOrderNo(String orderNo);

    int updateByPrimaryKeySelective(TomatomallOrder record);

    int updateByPrimaryKey(TomatomallOrder record);

    List<TomatomallOrder> findTomatomallOrderList(PageQueryUtil pageUtil);

    int getTotalTomatomallOrders(PageQueryUtil pageUtil);

    List<TomatomallOrder> selectByPrimaryKeys(@Param("orderIds") List<Long> orderIds);

    int checkOut(@Param("orderIds") List<Long> orderIds);

    int closeOrder(@Param("orderIds") List<Long> orderIds, @Param("orderStatus") int orderStatus);

    int closeOrderByOrderNoIfPrePay(@Param("orderNo") String orderNo, @Param("targetStatus") int targetStatus);

    List<TomatomallOrder> selectTimeoutPrePayOrders(@Param("expireBefore") Date expireBefore, @Param("limit") int limit);

    int checkDone(@Param("orderIds") List<Long> asList);
}