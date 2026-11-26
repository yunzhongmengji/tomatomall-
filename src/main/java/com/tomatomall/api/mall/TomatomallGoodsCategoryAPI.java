package com.tomatomall.api.mall;

import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import com.tomatomall.common.TomatomallException;
import com.tomatomall.common.ServiceResultEnum;
import com.tomatomall.api.mall.vo.TomatomallIndexCategoryVO;
import com.tomatomall.service.TomatomallCategoryService;
import com.tomatomall.util.Result;
import com.tomatomall.util.ResultGenerator;
import org.springframework.util.CollectionUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.annotation.Resource;
import java.util.List;

@RestController
@Api(value = "v1", tags = "3.Tomatomall 线上书城分类页面接口")
@RequestMapping("/api/v1")
public class TomatomallGoodsCategoryAPI {

    @Resource
    private TomatomallCategoryService tomatomallCategoryService;

    @GetMapping("/categories")
    @ApiOperation(value = "获取分类数据", notes = "分类页面使用")
    public Result<List<TomatomallIndexCategoryVO>> getCategories() {
        List<TomatomallIndexCategoryVO> categories = tomatomallCategoryService.getCategoriesForIndex();
        if (CollectionUtils.isEmpty(categories)) {
            TomatomallException.fail(ServiceResultEnum.DATA_NOT_EXIST.getResult());
        }
        return ResultGenerator.genSuccessResult(categories);
    }
}
