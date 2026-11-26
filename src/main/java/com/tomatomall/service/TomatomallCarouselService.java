package com.tomatomall.service;

import com.tomatomall.api.mall.vo.TomatomallIndexCarouselVO;
import com.tomatomall.entity.Carousel;
import com.tomatomall.util.PageQueryUtil;
import com.tomatomall.util.PageResult;

import java.util.List;

public interface TomatomallCarouselService {

    /**
     * 返回固定数量的轮播图对象(首页调用)
     *
     * @param number
     * @return
     */
    List<TomatomallIndexCarouselVO> getCarouselsForIndex(int number);

    /**
     * 后台分页
     *
     * @param pageUtil
     * @return
     */
    PageResult getCarouselPage(PageQueryUtil pageUtil);

    String saveCarousel(Carousel carousel);

    String updateCarousel(Carousel carousel);

    Carousel getCarouselById(Integer id);

    Boolean deleteBatch(Long[] ids);
}
