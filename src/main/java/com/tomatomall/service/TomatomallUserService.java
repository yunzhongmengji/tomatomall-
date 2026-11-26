package com.tomatomall.service;

import com.tomatomall.api.mall.param.MallUserUpdateParam;
import com.tomatomall.api.mall.vo.TokenVO;
import com.tomatomall.util.PageQueryUtil;
import com.tomatomall.util.PageResult;

public interface TomatomallUserService {

    String register(String loginName, String password);

    String login(String loginName, String passwordMD5);

    TokenVO loginWithDualToken(String loginName, String rawPassword);

    Boolean updateUserInfo(MallUserUpdateParam mallUser, Long userId);

    Boolean logout(Long userId);

    Boolean logout(Long userId, String accessToken);

    Boolean lockUsers(Long[] ids, int lockStatus);

    PageResult getTomatomallUsersPage(PageQueryUtil pageUtil);
}
