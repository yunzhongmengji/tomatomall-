package com.tomatomall.api.mall;

import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import com.tomatomall.api.mall.param.SaveCartItemParam;
import com.tomatomall.api.mall.param.UpdateCartItemParam;
import com.tomatomall.common.Constants;
import com.tomatomall.common.TomatomallException;
import com.tomatomall.common.ServiceResultEnum;
import com.tomatomall.config.annotation.TokenToMallUser;
import com.tomatomall.api.mall.vo.TomatomallShoppingCartItemVO;
import com.tomatomall.entity.MallUser;
import com.tomatomall.entity.TomatomallShoppingCartItem;
import com.tomatomall.service.TomatomallShoppingCartService;
import com.tomatomall.util.PageQueryUtil;
import com.tomatomall.util.PageResult;
import com.tomatomall.util.Result;
import com.tomatomall.util.ResultGenerator;
import org.springframework.util.CollectionUtils;
import org.springframework.web.bind.annotation.*;

import javax.annotation.Resource;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@Api(value = "v1", tags = "5.Tomatomall 线上书城购物车相关接口")
@RequestMapping("/api/v1")
public class TomatomallShoppingCartAPI {

    @Resource
    private TomatomallShoppingCartService tomatomallShoppingCartService;

    @GetMapping("/shop-cart/page")
    @ApiOperation(value = "购物车列表(每页默认5条)", notes = "传参为页码")
    public Result<PageResult<List<TomatomallShoppingCartItemVO>>> cartItemPageList(Integer pageNumber, @TokenToMallUser MallUser loginMallUser) {
        Map params = new HashMap(8);
        if (pageNumber == null || pageNumber < 1) {
            pageNumber = 1;
        }
        params.put("userId", loginMallUser.getUserId());
        params.put("page", pageNumber);
        params.put("limit", Constants.SHOPPING_CART_PAGE_LIMIT);
        //封装分页请求参数
        PageQueryUtil pageUtil = new PageQueryUtil(params);
        return ResultGenerator.genSuccessResult(tomatomallShoppingCartService.getMyShoppingCartItems(pageUtil));
    }

    @GetMapping("/shop-cart")
    @ApiOperation(value = "购物车列表(网页移动端不分页)", notes = "")
    public Result<List<TomatomallShoppingCartItemVO>> cartItemList(@TokenToMallUser MallUser loginMallUser) {
        return ResultGenerator.genSuccessResult(tomatomallShoppingCartService.getMyShoppingCartItems(loginMallUser.getUserId()));
    }

    @PostMapping("/shop-cart")
    @ApiOperation(value = "添加商品到购物车接口", notes = "传参为商品id、数量")
    public Result saveTomatomallShoppingCartItem(@RequestBody SaveCartItemParam saveCartItemParam,
                                                 @TokenToMallUser MallUser loginMallUser) {
        String saveResult = tomatomallShoppingCartService.saveTomatomallCartItem(saveCartItemParam, loginMallUser.getUserId());
        //添加成功
        if (ServiceResultEnum.SUCCESS.getResult().equals(saveResult)) {
            return ResultGenerator.genSuccessResult();
        }
        //添加失败
        return ResultGenerator.genFailResult(saveResult);
    }

    @PutMapping("/shop-cart")
    @ApiOperation(value = "修改购物项数据", notes = "传参为购物项id、数量")
    public Result updateTomatomallShoppingCartItem(@RequestBody UpdateCartItemParam updateCartItemParam,
                                                   @TokenToMallUser MallUser loginMallUser) {
        String updateResult = tomatomallShoppingCartService.updateTomatomallCartItem(updateCartItemParam, loginMallUser.getUserId());
        //修改成功
        if (ServiceResultEnum.SUCCESS.getResult().equals(updateResult)) {
            return ResultGenerator.genSuccessResult();
        }
        //修改失败
        return ResultGenerator.genFailResult(updateResult);
    }

    @DeleteMapping("/shop-cart/{tomatomallShoppingCartItemId}")
    @ApiOperation(value = "删除购物项", notes = "传参为购物项id")
    public Result updateTomatomallShoppingCartItem(@PathVariable("tomatomallShoppingCartItemId") Long tomatomallShoppingCartItemId,
                                                   @TokenToMallUser MallUser loginMallUser) {
        TomatomallShoppingCartItem tomatomallCartItemById = tomatomallShoppingCartService.getTomatomallCartItemById(tomatomallShoppingCartItemId);
        if (!loginMallUser.getUserId().equals(tomatomallCartItemById.getUserId())) {
            return ResultGenerator.genFailResult(ServiceResultEnum.REQUEST_FORBIDEN_ERROR.getResult());
        }
        Boolean deleteResult = tomatomallShoppingCartService.deleteById(tomatomallShoppingCartItemId,loginMallUser.getUserId());
        //删除成功
        if (deleteResult) {
            return ResultGenerator.genSuccessResult();
        }
        //删除失败
        return ResultGenerator.genFailResult(ServiceResultEnum.OPERATE_ERROR.getResult());
    }

    @GetMapping("/shop-cart/settle")
    @ApiOperation(value = "根据购物项id数组查询购物项明细", notes = "确认订单页面使用")
    public Result<List<TomatomallShoppingCartItemVO>> toSettle(Long[] cartItemIds, @TokenToMallUser MallUser loginMallUser) {
        if (cartItemIds.length < 1) {
            TomatomallException.fail("参数异常");
        }
        int priceTotal = 0;
        List<TomatomallShoppingCartItemVO> itemsForSettle = tomatomallShoppingCartService.getCartItemsForSettle(Arrays.asList(cartItemIds), loginMallUser.getUserId());
        if (CollectionUtils.isEmpty(itemsForSettle)) {
            //无数据则抛出异常
            TomatomallException.fail("参数异常");
        } else {
            //总价
            for (TomatomallShoppingCartItemVO tomatomallShoppingCartItemVO : itemsForSettle) {
                priceTotal += tomatomallShoppingCartItemVO.getGoodsCount() * tomatomallShoppingCartItemVO.getSellingPrice();
            }
            if (priceTotal < 1) {
                TomatomallException.fail("价格异常");
            }
        }
        return ResultGenerator.genSuccessResult(itemsForSettle);
    }
}
