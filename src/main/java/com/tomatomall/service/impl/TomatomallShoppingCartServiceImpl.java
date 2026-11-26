package com.tomatomall.service.impl;

import com.tomatomall.api.mall.param.SaveCartItemParam;
import com.tomatomall.api.mall.param.UpdateCartItemParam;
import com.tomatomall.common.Constants;
import com.tomatomall.common.TomatomallException;
import com.tomatomall.common.ServiceResultEnum;
import com.tomatomall.api.mall.vo.TomatomallShoppingCartItemVO;
import com.tomatomall.dao.TomatomallGoodsMapper;
import com.tomatomall.dao.TomatomallShoppingCartItemMapper;
import com.tomatomall.entity.TomatomallGoods;
import com.tomatomall.entity.TomatomallShoppingCartItem;
import com.tomatomall.service.TomatomallShoppingCartService;
import com.tomatomall.util.BeanUtil;
import com.tomatomall.util.PageQueryUtil;
import com.tomatomall.util.PageResult;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;

import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class TomatomallShoppingCartServiceImpl implements TomatomallShoppingCartService {

    @Autowired
    private TomatomallShoppingCartItemMapper tomatomallShoppingCartItemMapper;

    @Autowired
    private TomatomallGoodsMapper tomatomallGoodsMapper;

    @Override
    public String saveTomatomallCartItem(SaveCartItemParam saveCartItemParam, Long userId) {
        TomatomallShoppingCartItem temp = tomatomallShoppingCartItemMapper.selectByUserIdAndGoodsId(userId, saveCartItemParam.getGoodsId());
        if (temp != null) {
            //已存在则修改该记录
            TomatomallException.fail(ServiceResultEnum.SHOPPING_CART_ITEM_EXIST_ERROR.getResult());
        }
        TomatomallGoods tomatomallGoods = tomatomallGoodsMapper.selectByPrimaryKey(saveCartItemParam.getGoodsId());
        //商品为空
        if (tomatomallGoods == null) {
            return ServiceResultEnum.GOODS_NOT_EXIST.getResult();
        }
        int totalItem = tomatomallShoppingCartItemMapper.selectCountByUserId(userId);
        //超出单个商品的最大数量
        if (saveCartItemParam.getGoodsCount() < 1) {
            return ServiceResultEnum.SHOPPING_CART_ITEM_NUMBER_ERROR.getResult();
        }
        //超出单个商品的最大数量
        if (saveCartItemParam.getGoodsCount() > Constants.SHOPPING_CART_ITEM_LIMIT_NUMBER) {
            return ServiceResultEnum.SHOPPING_CART_ITEM_LIMIT_NUMBER_ERROR.getResult();
        }
        //超出最大数量
        if (totalItem > Constants.SHOPPING_CART_ITEM_TOTAL_NUMBER) {
            return ServiceResultEnum.SHOPPING_CART_ITEM_TOTAL_NUMBER_ERROR.getResult();
        }
        TomatomallShoppingCartItem tomatomallShoppingCartItem = new TomatomallShoppingCartItem();
        BeanUtil.copyProperties(saveCartItemParam, tomatomallShoppingCartItem);
        tomatomallShoppingCartItem.setUserId(userId);
        //保存记录
        if (tomatomallShoppingCartItemMapper.insertSelective(tomatomallShoppingCartItem) > 0) {
            return ServiceResultEnum.SUCCESS.getResult();
        }
        return ServiceResultEnum.DB_ERROR.getResult();
    }

    @Override
    public String updateTomatomallCartItem(UpdateCartItemParam updateCartItemParam, Long userId) {
        TomatomallShoppingCartItem tomatomallShoppingCartItemUpdate = tomatomallShoppingCartItemMapper.selectByPrimaryKey(updateCartItemParam.getCartItemId());
        if (tomatomallShoppingCartItemUpdate == null) {
            return ServiceResultEnum.DATA_NOT_EXIST.getResult();
        }
        if (!tomatomallShoppingCartItemUpdate.getUserId().equals(userId)) {
            TomatomallException.fail(ServiceResultEnum.REQUEST_FORBIDEN_ERROR.getResult());
        }
        //超出单个商品的最大数量
        if (updateCartItemParam.getGoodsCount() > Constants.SHOPPING_CART_ITEM_LIMIT_NUMBER) {
            return ServiceResultEnum.SHOPPING_CART_ITEM_LIMIT_NUMBER_ERROR.getResult();
        }
        //当前登录账号的userId与待修改的cartItem中userId不同，返回错误
        if (!tomatomallShoppingCartItemUpdate.getUserId().equals(userId)) {
            return ServiceResultEnum.NO_PERMISSION_ERROR.getResult();
        }
        //数值相同，则不执行数据操作
        if (updateCartItemParam.getGoodsCount().equals(tomatomallShoppingCartItemUpdate.getGoodsCount())) {
            return ServiceResultEnum.SUCCESS.getResult();
        }
        tomatomallShoppingCartItemUpdate.setGoodsCount(updateCartItemParam.getGoodsCount());
        tomatomallShoppingCartItemUpdate.setUpdateTime(new Date());
        //修改记录
        if (tomatomallShoppingCartItemMapper.updateByPrimaryKeySelective(tomatomallShoppingCartItemUpdate) > 0) {
            return ServiceResultEnum.SUCCESS.getResult();
        }
        return ServiceResultEnum.DB_ERROR.getResult();
    }

    @Override
    public TomatomallShoppingCartItem getTomatomallCartItemById(Long tomatomallShoppingCartItemId) {
        TomatomallShoppingCartItem tomatomallShoppingCartItem = tomatomallShoppingCartItemMapper.selectByPrimaryKey(tomatomallShoppingCartItemId);
        if (tomatomallShoppingCartItem == null) {
            TomatomallException.fail(ServiceResultEnum.DATA_NOT_EXIST.getResult());
        }
        return tomatomallShoppingCartItem;
    }

    @Override
    public Boolean deleteById(Long shoppingCartItemId, Long userId) {
        TomatomallShoppingCartItem tomatomallShoppingCartItem = tomatomallShoppingCartItemMapper.selectByPrimaryKey(shoppingCartItemId);
        if (tomatomallShoppingCartItem == null) {
            return false;
        }
        //userId不同不能删除
        if (!userId.equals(tomatomallShoppingCartItem.getUserId())) {
            return false;
        }
        return tomatomallShoppingCartItemMapper.deleteByPrimaryKey(shoppingCartItemId) > 0;
    }

    @Override
    public List<TomatomallShoppingCartItemVO> getMyShoppingCartItems(Long tomatomallUserId) {
        List<TomatomallShoppingCartItemVO> tomatomallShoppingCartItemVOS = new ArrayList<>();
        List<TomatomallShoppingCartItem> tomatomallShoppingCartItems = tomatomallShoppingCartItemMapper.selectByUserId(tomatomallUserId, Constants.SHOPPING_CART_ITEM_TOTAL_NUMBER);
        return getTomatomallShoppingCartItemVOS(tomatomallShoppingCartItemVOS, tomatomallShoppingCartItems);
    }

    @Override
    public List<TomatomallShoppingCartItemVO> getCartItemsForSettle(List<Long> cartItemIds, Long tomatomallUserId) {
        List<TomatomallShoppingCartItemVO> tomatomallShoppingCartItemVOS = new ArrayList<>();
        if (CollectionUtils.isEmpty(cartItemIds)) {
            TomatomallException.fail("购物项不能为空");
        }
        List<TomatomallShoppingCartItem> tomatomallShoppingCartItems = tomatomallShoppingCartItemMapper.selectByUserIdAndCartItemIds(tomatomallUserId, cartItemIds);
        if (CollectionUtils.isEmpty(tomatomallShoppingCartItems)) {
            TomatomallException.fail("购物项不能为空");
        }
        if (tomatomallShoppingCartItems.size() != cartItemIds.size()) {
            TomatomallException.fail("参数异常");
        }
        return getTomatomallShoppingCartItemVOS(tomatomallShoppingCartItemVOS, tomatomallShoppingCartItems);
    }

    /**
     * 数据转换
     *
     * @param tomatomallShoppingCartItemVOS
     * @param tomatomallShoppingCartItems
     * @return
     */
    private List<TomatomallShoppingCartItemVO> getTomatomallShoppingCartItemVOS(List<TomatomallShoppingCartItemVO> tomatomallShoppingCartItemVOS, List<TomatomallShoppingCartItem> tomatomallShoppingCartItems) {
        if (!CollectionUtils.isEmpty(tomatomallShoppingCartItems)) {
            //查询商品信息并做数据转换
            List<Long> tomatomallGoodsIds = tomatomallShoppingCartItems.stream().map(TomatomallShoppingCartItem::getGoodsId).collect(Collectors.toList());
            List<TomatomallGoods> tomatomallGoods = tomatomallGoodsMapper.selectByPrimaryKeys(tomatomallGoodsIds);
            Map<Long, TomatomallGoods> tomatomallGoodsMap = new HashMap<>();
            if (!CollectionUtils.isEmpty(tomatomallGoods)) {
                tomatomallGoodsMap = tomatomallGoods.stream().collect(Collectors.toMap(TomatomallGoods::getGoodsId, Function.identity(), (entity1, entity2) -> entity1));
            }
            for (TomatomallShoppingCartItem tomatomallShoppingCartItem : tomatomallShoppingCartItems) {
                TomatomallShoppingCartItemVO tomatomallShoppingCartItemVO = new TomatomallShoppingCartItemVO();
                BeanUtil.copyProperties(tomatomallShoppingCartItem, tomatomallShoppingCartItemVO);
                if (tomatomallGoodsMap.containsKey(tomatomallShoppingCartItem.getGoodsId())) {
                    TomatomallGoods tomatomallGoodsTemp = tomatomallGoodsMap.get(tomatomallShoppingCartItem.getGoodsId());
                    tomatomallShoppingCartItemVO.setGoodsCoverImg(tomatomallGoodsTemp.getGoodsCoverImg());
                    String goodsName = tomatomallGoodsTemp.getGoodsName();
                    // 字符串过长导致文字超出的问题
                    if (goodsName.length() > 28) {
                        goodsName = goodsName.substring(0, 28) + "...";
                    }
                    tomatomallShoppingCartItemVO.setGoodsName(goodsName);
                    tomatomallShoppingCartItemVO.setSellingPrice(tomatomallGoodsTemp.getSellingPrice());
                    tomatomallShoppingCartItemVOS.add(tomatomallShoppingCartItemVO);
                }
            }
        }
        return tomatomallShoppingCartItemVOS;
    }

    @Override
    public PageResult getMyShoppingCartItems(PageQueryUtil pageUtil) {
        List<TomatomallShoppingCartItemVO> tomatomallShoppingCartItemVOS = new ArrayList<>();
        List<TomatomallShoppingCartItem> tomatomallShoppingCartItems = tomatomallShoppingCartItemMapper.findMyTomatomallCartItems(pageUtil);
        int total = tomatomallShoppingCartItemMapper.getTotalMyTomatomallCartItems(pageUtil);
        PageResult pageResult = new PageResult(getTomatomallShoppingCartItemVOS(tomatomallShoppingCartItemVOS, tomatomallShoppingCartItems), total, pageUtil.getLimit(), pageUtil.getPage());
        return pageResult;
    }
}
