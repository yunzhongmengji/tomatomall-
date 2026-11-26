package com.tomatomall.dao;

import com.tomatomall.entity.TomatomallShoppingCartItem;
import com.tomatomall.util.PageQueryUtil;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface TomatomallShoppingCartItemMapper {
    int deleteByPrimaryKey(Long cartItemId);

    int insert(TomatomallShoppingCartItem record);

    int insertSelective(TomatomallShoppingCartItem record);

    TomatomallShoppingCartItem selectByPrimaryKey(Long cartItemId);

    TomatomallShoppingCartItem selectByUserIdAndGoodsId(@Param("tomatomallUserId") Long tomatomallUserId, @Param("goodsId") Long goodsId);

    List<TomatomallShoppingCartItem> selectByUserId(@Param("tomatomallUserId") Long tomatomallUserId, @Param("number") int number);

    List<TomatomallShoppingCartItem> selectByUserIdAndCartItemIds(@Param("tomatomallUserId") Long tomatomallUserId, @Param("cartItemIds") List<Long> cartItemIds);

    int selectCountByUserId(Long tomatomallUserId);

    int updateByPrimaryKeySelective(TomatomallShoppingCartItem record);

    int updateByPrimaryKey(TomatomallShoppingCartItem record);

    int deleteBatch(List<Long> ids);

    List<TomatomallShoppingCartItem> findMyTomatomallCartItems(PageQueryUtil pageUtil);

    int getTotalMyTomatomallCartItems(PageQueryUtil pageUtil);
}