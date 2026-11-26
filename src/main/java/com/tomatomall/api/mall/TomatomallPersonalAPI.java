package com.tomatomall.api.mall;

import io.swagger.annotations.*;
import com.tomatomall.api.mall.param.MallUserLoginParam;
import com.tomatomall.api.mall.param.MallUserRegisterParam;
import com.tomatomall.api.mall.param.MallUserUpdateParam;
import com.tomatomall.common.Constants;
import com.tomatomall.common.ServiceResultEnum;
import com.tomatomall.config.annotation.TokenToMallUser;
import com.tomatomall.api.mall.vo.TomatomallUserVO;
import com.tomatomall.api.mall.vo.TokenVO;
import com.tomatomall.entity.MallUser;
import com.tomatomall.security.JwtAuthenticationFilter;
import com.tomatomall.service.TomatomallUserService;
import com.tomatomall.util.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.*;

import javax.annotation.Resource;
import javax.servlet.http.HttpServletRequest;
import javax.validation.Valid;

@RestController
@Api(value = "v1", tags = "2.Tomatomall 线上书城用户操作相关接口")
@RequestMapping("/api/v1")
public class TomatomallPersonalAPI {

    @Resource
    private TomatomallUserService tomatomallUserService;

    private static final Logger logger = LoggerFactory.getLogger(TomatomallPersonalAPI.class);

    @PostMapping("/user/login")
    @ApiOperation(value = "登录接口", notes = "返回双Token(AccessToken + RefreshToken)")
    public Result<TokenVO> login(@RequestBody @Valid MallUserLoginParam mallUserLoginParam) {
        if (!NumberUtil.isPhone(mallUserLoginParam.getLoginName())) {
            return ResultGenerator.genFailResult(ServiceResultEnum.LOGIN_NAME_IS_NOT_PHONE.getResult());
        }
        TokenVO tokenVO = tomatomallUserService.loginWithDualToken(
                mallUserLoginParam.getLoginName(), mallUserLoginParam.getPasswordMd5());
        logger.info("login api,loginName={}", mallUserLoginParam.getLoginName());
        return ResultGenerator.genSuccessResult(tokenVO);
    }

    @PostMapping("/user/logout")
    @ApiOperation(value = "登出接口", notes = "清理Redis中RefreshToken并将当前AccessToken加入黑名单")
    public Result<String> logout(@TokenToMallUser MallUser loginMallUser, HttpServletRequest request) {
        String accessToken = JwtAuthenticationFilter.resolveToken(request);
        Boolean logoutResult = tomatomallUserService.logout(loginMallUser.getUserId(), accessToken);
        logger.info("logout api,loginMallUser={}", loginMallUser.getUserId());
        if (logoutResult) {
            return ResultGenerator.genSuccessResult();
        }
        return ResultGenerator.genFailResult("logout error");
    }


    @PostMapping("/user/register")
    @ApiOperation(value = "用户注册", notes = "")
    public Result register(@RequestBody @Valid MallUserRegisterParam mallUserRegisterParam) {
        if (!NumberUtil.isPhone(mallUserRegisterParam.getLoginName())){
            return ResultGenerator.genFailResult(ServiceResultEnum.LOGIN_NAME_IS_NOT_PHONE.getResult());
        }
        String registerResult = tomatomallUserService.register(mallUserRegisterParam.getLoginName(), mallUserRegisterParam.getPassword());

        logger.info("register api,loginName={},loginResult={}", mallUserRegisterParam.getLoginName(), registerResult);

        //注册成功
        if (ServiceResultEnum.SUCCESS.getResult().equals(registerResult)) {
            return ResultGenerator.genSuccessResult();
        }
        //注册失败
        return ResultGenerator.genFailResult(registerResult);
    }

    @PutMapping("/user/info")
    @ApiOperation(value = "修改用户信息", notes = "")
    public Result updateInfo(@RequestBody @ApiParam("用户信息") MallUserUpdateParam mallUserUpdateParam, @TokenToMallUser MallUser loginMallUser) {
        Boolean flag = tomatomallUserService.updateUserInfo(mallUserUpdateParam, loginMallUser.getUserId());
        if (flag) {
            //返回成功
            Result result = ResultGenerator.genSuccessResult();
            return result;
        } else {
            //返回失败
            Result result = ResultGenerator.genFailResult("修改失败");
            return result;
        }
    }

    @GetMapping("/user/info")
    @ApiOperation(value = "获取用户信息", notes = "")
    public Result<TomatomallUserVO> getUserDetail(@TokenToMallUser MallUser loginMallUser) {
        //已登录则直接返回
        TomatomallUserVO mallUserVO = new TomatomallUserVO();
        BeanUtil.copyProperties(loginMallUser, mallUserVO);
        return ResultGenerator.genSuccessResult(mallUserVO);
    }
}
