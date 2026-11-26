package com.tomatomall.service;

import com.tomatomall.entity.TomatomallGoods;
import com.tomatomall.util.PageQueryUtil;
import com.tomatomall.util.PageResult;

import java.util.List;

public interface TomatomallGoodsService {
    /**
     * 后台分页
     *
     * @param pageUtil
     * @return
     */
    PageResult getTomatomallGoodsPage(PageQueryUtil pageUtil);

    /**
     * 添加商品
     *
     * @param goods
     * @return
     */
    String saveTomatomallGoods(TomatomallGoods goods);

    /**
     * 批量新增商品数据
     *
     * @param tomatomallGoodsList
     * @return
     */
    void batchSaveTomatomallGoods(List<TomatomallGoods> tomatomallGoodsList);

    /**
     * 修改商品信息
     *
     * @param goods
     * @return
     */
    String updateTomatomallGoods(TomatomallGoods goods);

    /**
     * 批量修改销售状态(上架下架)
     *
     * @param ids
     * @return
     */
    Boolean batchUpdateSellStatus(Long[] ids, int sellStatus);

    /**
     * 获取商品详情
     *
     * @param id
     * @return
     */
    TomatomallGoods getTomatomallGoodsById(Long id);

    /**
     * 商品搜索
     *
     * @param pageUtil
     * @return
     */
    PageResult searchTomatomallGoods(PageQueryUtil pageUtil);
}
