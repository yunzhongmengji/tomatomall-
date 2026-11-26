package com.tomatomall.service;

import com.tomatomall.api.mall.vo.TokenVO;
import com.tomatomall.entity.AdminUser;

public interface AdminUserService {

    String login(String userName, String password);

    TokenVO loginWithDualToken(String userName, String rawPassword);

    AdminUser getUserDetailById(Long loginUserId);

    Boolean updatePassword(Long loginUserId, String originalPassword, String newPassword);

    Boolean updateName(Long loginUserId, String loginUserName, String nickName);

    Boolean logout(Long adminUserId);

    Boolean logout(Long adminUserId, String accessToken);

}
