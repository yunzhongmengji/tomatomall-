package com.tomatomall.service;

import com.tomatomall.api.mall.vo.TomatomallIndexConfigGoodsVO;
import com.tomatomall.entity.IndexConfig;
import com.tomatomall.util.PageQueryUtil;
import com.tomatomall.util.PageResult;

import java.util.List;

public interface TomatomallIndexConfigService {

    /**
     * 返回固定数量的首页配置商品对象(首页调用)
     *
     * @param number
     * @return
     */
    List<TomatomallIndexConfigGoodsVO> getConfigGoodsesForIndex(int configType, int number);

    /**
     * 后台分页
     *
     * @param pageUtil
     * @return
     */
    PageResult getConfigsPage(PageQueryUtil pageUtil);

    String saveIndexConfig(IndexConfig indexConfig);

    String updateIndexConfig(IndexConfig indexConfig);

    IndexConfig getIndexConfigById(Long id);

    Boolean deleteBatch(Long[] ids);
}
