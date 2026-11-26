package com.tomatomall.service.impl;

import com.tomatomall.api.mall.vo.TomatomallSearchGoodsVO;
import com.tomatomall.cache.MultiLevelCacheService;
import com.tomatomall.common.TomatomallCategoryLevelEnum;
import com.tomatomall.common.TomatomallException;
import com.tomatomall.common.ServiceResultEnum;
import com.tomatomall.dao.GoodsCategoryMapper;
import com.tomatomall.dao.TomatomallGoodsMapper;
import com.tomatomall.entity.GoodsCategory;
import com.tomatomall.entity.TomatomallGoods;
import com.tomatomall.service.TomatomallGoodsService;
import com.tomatomall.stock.RedisStockService;
import com.tomatomall.util.BeanUtil;
import com.tomatomall.util.PageQueryUtil;
import com.tomatomall.util.PageResult;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;

@Service
public class TomatomallGoodsServiceImpl implements TomatomallGoodsService {

    @Autowired
    private TomatomallGoodsMapper goodsMapper;
    @Autowired
    private GoodsCategoryMapper goodsCategoryMapper;
    @Autowired
    private MultiLevelCacheService multiLevelCacheService;
    @Autowired
    private RedisStockService redisStockService;

    @Override
    public PageResult getTomatomallGoodsPage(PageQueryUtil pageUtil) {
        List<TomatomallGoods> goodsList = goodsMapper.findTomatomallGoodsList(pageUtil);
        int total = goodsMapper.getTotalTomatomallGoods(pageUtil);
        PageResult pageResult = new PageResult(goodsList, total, pageUtil.getLimit(), pageUtil.getPage());
        return pageResult;
    }

    @Override
    public String saveTomatomallGoods(TomatomallGoods goods) {
        GoodsCategory goodsCategory = goodsCategoryMapper.selectByPrimaryKey(goods.getGoodsCategoryId());
        // 分类不存在或者不是三级分类，则该参数字段异常
        if (goodsCategory == null || goodsCategory.getCategoryLevel().intValue() != TomatomallCategoryLevelEnum.LEVEL_THREE.getLevel()) {
            return ServiceResultEnum.GOODS_CATEGORY_ERROR.getResult();
        }
        if (goodsMapper.selectByCategoryIdAndName(goods.getGoodsName(), goods.getGoodsCategoryId()) != null) {
            return ServiceResultEnum.SAME_GOODS_EXIST.getResult();
        }
        if (goodsMapper.insertSelective(goods) > 0) {
            return ServiceResultEnum.SUCCESS.getResult();
        }
        return ServiceResultEnum.DB_ERROR.getResult();
    }

    @Override
    public void batchSaveTomatomallGoods(List<TomatomallGoods> tomatomallGoodsList) {
        if (!CollectionUtils.isEmpty(tomatomallGoodsList)) {
            goodsMapper.batchInsert(tomatomallGoodsList);
        }
    }

    @Override
    public String updateTomatomallGoods(TomatomallGoods goods) {
        GoodsCategory goodsCategory = goodsCategoryMapper.selectByPrimaryKey(goods.getGoodsCategoryId());
        // 分类不存在或者不是三级分类，则该参数字段异常
        if (goodsCategory == null || goodsCategory.getCategoryLevel().intValue() != TomatomallCategoryLevelEnum.LEVEL_THREE.getLevel()) {
            return ServiceResultEnum.GOODS_CATEGORY_ERROR.getResult();
        }
        TomatomallGoods temp = goodsMapper.selectByPrimaryKey(goods.getGoodsId());
        if (temp == null) {
            return ServiceResultEnum.DATA_NOT_EXIST.getResult();
        }
        TomatomallGoods temp2 = goodsMapper.selectByCategoryIdAndName(goods.getGoodsName(), goods.getGoodsCategoryId());
        if (temp2 != null && !temp2.getGoodsId().equals(goods.getGoodsId())) {
            //name和分类id相同且不同id 不能继续修改
            return ServiceResultEnum.SAME_GOODS_EXIST.getResult();
        }
        goods.setUpdateTime(new Date());
        if (goodsMapper.updateByPrimaryKeySelective(goods) > 0) {
            redisStockService.syncStockIfPresent(goods.getGoodsId(), goods.getStockNum());
            multiLevelCacheService.evict(MultiLevelCacheService.GOODS_DETAIL_KEY_PREFIX + goods.getGoodsId());
            multiLevelCacheService.evictByPrefix(MultiLevelCacheService.INDEX_GOODS_KEY_PREFIX);
            return ServiceResultEnum.SUCCESS.getResult();
        }
        return ServiceResultEnum.DB_ERROR.getResult();
    }

    @Override
    public TomatomallGoods getTomatomallGoodsById(Long id) {
        String cacheKey = MultiLevelCacheService.GOODS_DETAIL_KEY_PREFIX + id;
        TomatomallGoods tomatomallGoods = multiLevelCacheService.getOrLoad(
                cacheKey, () -> goodsMapper.selectByPrimaryKey(id));
        if (tomatomallGoods == null) {
            TomatomallException.fail(ServiceResultEnum.GOODS_NOT_EXIST.getResult());
        }
        return tomatomallGoods;
    }

    @Override
    public Boolean batchUpdateSellStatus(Long[] ids, int sellStatus) {
        boolean updated = goodsMapper.batchUpdateSellStatus(ids, sellStatus) > 0;
        if (updated && ids != null) {
            for (Long id : ids) {
                multiLevelCacheService.evict(MultiLevelCacheService.GOODS_DETAIL_KEY_PREFIX + id);
            }
            multiLevelCacheService.evictByPrefix(MultiLevelCacheService.INDEX_GOODS_KEY_PREFIX);
        }
        return updated;
    }

    @Override
    public PageResult searchTomatomallGoods(PageQueryUtil pageUtil) {
        List<TomatomallGoods> goodsList = goodsMapper.findTomatomallGoodsListBySearch(pageUtil);
        int total = goodsMapper.getTotalTomatomallGoodsBySearch(pageUtil);
        List<TomatomallSearchGoodsVO> tomatomallSearchGoodsVOS = new ArrayList<>();
        if (!CollectionUtils.isEmpty(goodsList)) {
            tomatomallSearchGoodsVOS = BeanUtil.copyList(goodsList, TomatomallSearchGoodsVO.class);
            for (TomatomallSearchGoodsVO tomatomallSearchGoodsVO : tomatomallSearchGoodsVOS) {
                String goodsName = tomatomallSearchGoodsVO.getGoodsName();
                String goodsIntro = tomatomallSearchGoodsVO.getGoodsIntro();
                // 字符串过长导致文字超出的问题
                if (goodsName.length() > 28) {
                    goodsName = goodsName.substring(0, 28) + "...";
                    tomatomallSearchGoodsVO.setGoodsName(goodsName);
                }
                if (goodsIntro.length() > 30) {
                    goodsIntro = goodsIntro.substring(0, 30) + "...";
                    tomatomallSearchGoodsVO.setGoodsIntro(goodsIntro);
                }
            }
        }
        PageResult pageResult = new PageResult(tomatomallSearchGoodsVOS, total, pageUtil.getLimit(), pageUtil.getPage());
        return pageResult;
    }
}
