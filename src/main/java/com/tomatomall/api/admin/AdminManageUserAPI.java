package com.tomatomall.api.admin;

import io.swagger.annotations.Api;
import com.tomatomall.api.admin.param.AdminLoginParam;
import com.tomatomall.api.admin.param.UpdateAdminNameParam;
import com.tomatomall.api.admin.param.UpdateAdminPasswordParam;
import com.tomatomall.api.mall.vo.TokenVO;
import com.tomatomall.common.ServiceResultEnum;
import com.tomatomall.config.annotation.TokenToAdminUser;
import com.tomatomall.entity.AdminUser;
import com.tomatomall.entity.AdminUserToken;
import com.tomatomall.security.JwtAuthenticationFilter;
import com.tomatomall.service.AdminUserService;
import com.tomatomall.util.Result;
import com.tomatomall.util.ResultGenerator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;

import javax.annotation.Resource;
import javax.servlet.http.HttpServletRequest;
import javax.validation.Valid;

@RestController
@Api(value = "v1", tags = "8-0.后台管理系统管理员模块接口")
@RequestMapping("/manage-api/v1")
public class AdminManageUserAPI {

    @Resource
    private AdminUserService adminUserService;

    private static final Logger logger = LoggerFactory.getLogger(AdminManageUserAPI.class);

    @RequestMapping(value = "/adminUser/login", method = RequestMethod.POST)
    public Result<TokenVO> login(@RequestBody @Valid AdminLoginParam adminLoginParam) {
        TokenVO tokenVO = adminUserService.loginWithDualToken(
                adminLoginParam.getUserName(), adminLoginParam.getPasswordMd5());
        logger.info("manage login api,adminName={}", adminLoginParam.getUserName());
        return ResultGenerator.genSuccessResult(tokenVO);
    }

    @PreAuthorize("hasRole('ADMIN')")
    @RequestMapping(value = "/adminUser/profile", method = RequestMethod.GET)
    public Result profile(@TokenToAdminUser AdminUserToken adminUser) {
        logger.info("adminUser:{}", adminUser.toString());
        AdminUser adminUserEntity = adminUserService.getUserDetailById(adminUser.getAdminUserId());
        if (adminUserEntity != null) {
            adminUserEntity.setLoginPassword("******");
            Result result = ResultGenerator.genSuccessResult();
            result.setData(adminUserEntity);
            return result;
        }
        return ResultGenerator.genFailResult(ServiceResultEnum.DATA_NOT_EXIST.getResult());
    }

    @PreAuthorize("hasRole('ADMIN')")
    @RequestMapping(value = "/adminUser/password", method = RequestMethod.PUT)
    public Result passwordUpdate(@RequestBody @Valid UpdateAdminPasswordParam adminPasswordParam, @TokenToAdminUser AdminUserToken adminUser) {
        logger.info("adminUser:{}", adminUser.toString());
        if (adminUserService.updatePassword(adminUser.getAdminUserId(), adminPasswordParam.getOriginalPassword(), adminPasswordParam.getNewPassword())) {
            return ResultGenerator.genSuccessResult();
        } else {
            return ResultGenerator.genFailResult(ServiceResultEnum.DB_ERROR.getResult());
        }
    }

    @PreAuthorize("hasRole('ADMIN')")
    @RequestMapping(value = "/adminUser/name", method = RequestMethod.PUT)
    public Result nameUpdate(@RequestBody @Valid UpdateAdminNameParam adminNameParam, @TokenToAdminUser AdminUserToken adminUser) {
        logger.info("adminUser:{}", adminUser.toString());
        if (adminUserService.updateName(adminUser.getAdminUserId(), adminNameParam.getLoginUserName(), adminNameParam.getNickName())) {
            return ResultGenerator.genSuccessResult();
        } else {
            return ResultGenerator.genFailResult(ServiceResultEnum.DB_ERROR.getResult());
        }
    }

    @PreAuthorize("hasRole('ADMIN')")
    @RequestMapping(value = "/logout", method = RequestMethod.DELETE)
    public Result logout(@TokenToAdminUser AdminUserToken adminUser, HttpServletRequest request) {
        logger.info("adminUser:{}", adminUser.toString());
        String accessToken = JwtAuthenticationFilter.resolveToken(request);
        adminUserService.logout(adminUser.getAdminUserId(), accessToken);
        return ResultGenerator.genSuccessResult();
    }

}