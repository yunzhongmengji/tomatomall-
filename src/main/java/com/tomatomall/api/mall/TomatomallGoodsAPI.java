package com.tomatomall.api.mall;

import io.swagger.annotations.*;
import com.tomatomall.api.mall.vo.TomatomallSearchGoodsVO;
import com.tomatomall.common.Constants;
import com.tomatomall.common.TomatomallException;
import com.tomatomall.common.ServiceResultEnum;
import com.tomatomall.config.annotation.TokenToMallUser;
import com.tomatomall.api.mall.vo.TomatomallGoodsDetailVO;
import com.tomatomall.entity.MallUser;
import com.tomatomall.entity.TomatomallGoods;
import com.tomatomall.service.TomatomallGoodsService;
import com.tomatomall.util.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;

import javax.annotation.Resource;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@Api(value = "v1", tags = "4.Tomatomall 线上书城商品相关接口")
@RequestMapping("/api/v1")
public class TomatomallGoodsAPI {

    private static final Logger logger = LoggerFactory.getLogger(TomatomallGoodsAPI.class);

    @Resource
    private TomatomallGoodsService tomatomallGoodsService;

    @GetMapping("/search")
    @ApiOperation(value = "商品搜索接口", notes = "根据关键字和分类id进行搜索")
    public Result<PageResult<List<TomatomallSearchGoodsVO>>> search(@RequestParam(required = false) @ApiParam(value = "搜索关键字") String keyword,
                                                                    @RequestParam(required = false) @ApiParam(value = "分类id") Long goodsCategoryId,
                                                                    @RequestParam(required = false) @ApiParam(value = "orderBy") String orderBy,
                                                                    @RequestParam(required = false) @ApiParam(value = "页码") Integer pageNumber,
                                                                    @TokenToMallUser(required = false) MallUser loginMallUser) {
        
        logger.info("goods search api,keyword={},goodsCategoryId={},orderBy={},pageNumber={},userId={}", keyword, goodsCategoryId, orderBy, pageNumber, loginMallUser != null ? loginMallUser.getUserId() : "anonymous");

        Map params = new HashMap(8);
        //两个搜索参数都为空，直接返回异常
        if (goodsCategoryId == null && !StringUtils.hasText(keyword)) {
            TomatomallException.fail("非法的搜索参数");
        }
        if (pageNumber == null || pageNumber < 1) {
            pageNumber = 1;
        }
        params.put("goodsCategoryId", goodsCategoryId);
        params.put("page", pageNumber);
        params.put("limit", Constants.GOODS_SEARCH_PAGE_LIMIT);
        //对keyword做过滤 去掉空格
        if (StringUtils.hasText(keyword)) {
            params.put("keyword", keyword);
        }
        if (StringUtils.hasText(orderBy)) {
            params.put("orderBy", orderBy);
        }
        //搜索上架状态下的商品
        params.put("goodsSellStatus", Constants.SELL_STATUS_UP);
        //封装商品数据
        PageQueryUtil pageUtil = new PageQueryUtil(params);
        return ResultGenerator.genSuccessResult(tomatomallGoodsService.searchTomatomallGoods(pageUtil));
    }

    @GetMapping("/goods/detail/{goodsId}")
    @ApiOperation(value = "商品详情接口", notes = "传参为商品id")
    public Result<TomatomallGoodsDetailVO> goodsDetail(@ApiParam(value = "商品id") @PathVariable("goodsId") Long goodsId, @TokenToMallUser(required = false) MallUser loginMallUser) {
        logger.info("goods detail api,goodsId={},userId={}", goodsId, loginMallUser != null ? loginMallUser.getUserId() : "anonymous");
        if (goodsId < 1) {
            return ResultGenerator.genFailResult("参数异常");
        }
        TomatomallGoods goods = tomatomallGoodsService.getTomatomallGoodsById(goodsId);
        if (Constants.SELL_STATUS_UP != goods.getGoodsSellStatus()) {
            TomatomallException.fail(ServiceResultEnum.GOODS_PUT_DOWN.getResult());
        }
        TomatomallGoodsDetailVO goodsDetailVO = new TomatomallGoodsDetailVO();
        BeanUtil.copyProperties(goods, goodsDetailVO);
        goodsDetailVO.setGoodsCarouselList(goods.getGoodsCarousel().split(","));
        return ResultGenerator.genSuccessResult(goodsDetailVO);
    }

}
