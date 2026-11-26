package com.tomatomall.dao;

import com.tomatomall.entity.TomatomallOrderAddress;

public interface TomatomallOrderAddressMapper {
    int deleteByPrimaryKey(Long orderId);

    int insert(TomatomallOrderAddress record);

    int insertSelective(TomatomallOrderAddress record);

    TomatomallOrderAddress selectByPrimaryKey(Long orderId);

    int updateByPrimaryKeySelective(TomatomallOrderAddress record);

    int updateByPrimaryKey(TomatomallOrderAddress record);
}