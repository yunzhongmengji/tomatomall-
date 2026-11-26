package com.tomatomall.service;

import com.tomatomall.api.mall.param.SaveCartItemParam;
import com.tomatomall.api.mall.param.UpdateCartItemParam;
import com.tomatomall.api.mall.vo.TomatomallShoppingCartItemVO;
import com.tomatomall.entity.TomatomallShoppingCartItem;
import com.tomatomall.util.PageQueryUtil;
import com.tomatomall.util.PageResult;

import java.util.List;

public interface TomatomallShoppingCartService {

    /**
     * 保存商品至购物车中
     *
     * @param saveCartItemParam
     * @param userId
     * @return
     */
    String saveTomatomallCartItem(SaveCartItemParam saveCartItemParam, Long userId);

    /**
     * 修改购物车中的属性
     *
     * @param updateCartItemParam
     * @param userId
     * @return
     */
    String updateTomatomallCartItem(UpdateCartItemParam updateCartItemParam, Long userId);

    /**
     * 获取购物项详情
     *
     * @param tomatomallShoppingCartItemId
     * @return
     */
    TomatomallShoppingCartItem getTomatomallCartItemById(Long tomatomallShoppingCartItemId);

    /**
     * 删除购物车中的商品
     *
     *
     * @param shoppingCartItemId
     * @param userId
     * @return
     */
    Boolean deleteById(Long shoppingCartItemId, Long userId);

    /**
     * 获取我的购物车中的列表数据
     *
     * @param tomatomallUserId
     * @return
     */
    List<TomatomallShoppingCartItemVO> getMyShoppingCartItems(Long tomatomallUserId);

    /**
     * 根据userId和cartItemIds获取对应的购物项记录
     *
     * @param cartItemIds
     * @param tomatomallUserId
     * @return
     */
    List<TomatomallShoppingCartItemVO> getCartItemsForSettle(List<Long> cartItemIds, Long tomatomallUserId);

    /**
     * 我的购物车(分页数据)
     *
     * @param pageUtil
     * @return
     */
    PageResult getMyShoppingCartItems(PageQueryUtil pageUtil);
}
