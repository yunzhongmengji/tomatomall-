package com.tomatomall.api.mall;

import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import com.tomatomall.common.Constants;
import com.tomatomall.common.IndexConfigTypeEnum;
import com.tomatomall.api.mall.vo.IndexInfoVO;
import com.tomatomall.api.mall.vo.TomatomallIndexCarouselVO;
import com.tomatomall.api.mall.vo.TomatomallIndexConfigGoodsVO;
import com.tomatomall.service.TomatomallCarouselService;
import com.tomatomall.service.TomatomallIndexConfigService;
import com.tomatomall.util.Result;
import com.tomatomall.util.ResultGenerator;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.annotation.Resource;
import java.util.List;

@RestController
@Api(value = "v1", tags = "1.Tomatomall 线上书城首页接口")
@RequestMapping("/api/v1")
public class TomatomallIndexAPI {

    @Resource
    private TomatomallCarouselService tomatomallCarouselService;

    @Resource
    private TomatomallIndexConfigService tomatomallIndexConfigService;

    @GetMapping("/index-infos")
    @ApiOperation(value = "获取首页数据", notes = "轮播图、新品、推荐等")
    public Result<IndexInfoVO> indexInfo() {
        IndexInfoVO indexInfoVO = new IndexInfoVO();
        List<TomatomallIndexCarouselVO> carousels = tomatomallCarouselService.getCarouselsForIndex(Constants.INDEX_CAROUSEL_NUMBER);
        List<TomatomallIndexConfigGoodsVO> hotGoodses = tomatomallIndexConfigService.getConfigGoodsesForIndex(IndexConfigTypeEnum.INDEX_GOODS_HOT.getType(), Constants.INDEX_GOODS_HOT_NUMBER);
        List<TomatomallIndexConfigGoodsVO> newGoodses = tomatomallIndexConfigService.getConfigGoodsesForIndex(IndexConfigTypeEnum.INDEX_GOODS_NEW.getType(), Constants.INDEX_GOODS_NEW_NUMBER);
        List<TomatomallIndexConfigGoodsVO> recommendGoodses = tomatomallIndexConfigService.getConfigGoodsesForIndex(IndexConfigTypeEnum.INDEX_GOODS_RECOMMOND.getType(), Constants.INDEX_GOODS_RECOMMOND_NUMBER);
        indexInfoVO.setCarousels(carousels);
        indexInfoVO.setHotGoodses(hotGoodses);
        indexInfoVO.setNewGoodses(newGoodses);
        indexInfoVO.setRecommendGoodses(recommendGoodses);
        return ResultGenerator.genSuccessResult(indexInfoVO);
    }
}
