package com.tomatomall.service.impl;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import com.tomatomall.api.mall.param.MallUserUpdateParam;
import com.tomatomall.api.mall.vo.TokenVO;
import com.tomatomall.common.Constants;
import com.tomatomall.common.TomatomallException;
import com.tomatomall.common.ServiceResultEnum;
import com.tomatomall.dao.MallUserMapper;
import com.tomatomall.entity.MallUser;
import com.tomatomall.security.JwtTokenProvider;
import com.tomatomall.security.PasswordCompatHelper;
import com.tomatomall.security.TokenRedisService;
import com.tomatomall.service.TomatomallUserService;
import com.tomatomall.util.PageQueryUtil;
import com.tomatomall.util.PageResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.util.DigestUtils;
import org.springframework.util.StringUtils;

import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.List;

@Service
public class TomatomallUserServiceImpl implements TomatomallUserService {

    private static final Logger logger = LoggerFactory.getLogger(TomatomallUserServiceImpl.class);

    @Autowired
    private MallUserMapper mallUserMapper;
    @Autowired
    private PasswordCompatHelper passwordCompatHelper;
    @Autowired
    private JwtTokenProvider jwtTokenProvider;
    @Autowired
    private TokenRedisService tokenRedisService;

    @Override
    public String register(String loginName, String password) {
        if (mallUserMapper.selectByLoginName(loginName) != null) {
            return ServiceResultEnum.SAME_LOGIN_NAME_EXIST.getResult();
        }
        MallUser registerUser = new MallUser();
        registerUser.setLoginName(loginName);
        registerUser.setNickName(loginName);
        registerUser.setIntroduceSign(Constants.USER_INTRO);
        registerUser.setPasswordMd5(passwordCompatHelper.encode(password));
        if (mallUserMapper.insertSelective(registerUser) > 0) {
            return ServiceResultEnum.SUCCESS.getResult();
        }
        return ServiceResultEnum.DB_ERROR.getResult();
    }

    @Override
    public String login(String loginName, String passwordMD5) {
        TokenVO tokenVO = loginWithDualToken(loginName, passwordMD5);
        return tokenVO.getAccessToken();
    }

    @Override
    public TokenVO loginWithDualToken(String loginName, String rawPassword) {
        MallUser user = mallUserMapper.selectByLoginName(loginName);
        if (user == null || !passwordCompatHelper.matches(rawPassword, user.getPasswordMd5())) {
            TomatomallException.fail(ServiceResultEnum.LOGIN_ERROR.getResult());
        }
        if (user.getLockedFlag() == 1) {
            TomatomallException.fail(ServiceResultEnum.LOGIN_USER_LOCKED_ERROR.getResult());
        }
        // Lazily upgrade legacy MD5 password to BCrypt if column supports it
        if (!passwordCompatHelper.isBcryptHash(user.getPasswordMd5())) {
            try {
                MallUser upgrade = new MallUser();
                upgrade.setUserId(user.getUserId());
                upgrade.setPasswordMd5(passwordCompatHelper.encode(rawPassword));
                mallUserMapper.updateByPrimaryKeySelective(upgrade);
            } catch (Exception ex) {
                logger.warn("Skipped lazy BCrypt upgrade for userId={}: {}", user.getUserId(), ex.getMessage());
            }
        }
        List<String> roles = Collections.singletonList(JwtTokenProvider.ROLE_USER);
        String accessToken = jwtTokenProvider.generateAccessToken(
                user.getUserId(), user.getLoginName(), JwtTokenProvider.USER_TYPE_MALL, roles);
        String refreshToken = jwtTokenProvider.generateRefreshToken(
                user.getUserId(), user.getLoginName(), JwtTokenProvider.USER_TYPE_MALL, roles);

        tokenRedisService.saveRefreshToken(
                JwtTokenProvider.USER_TYPE_MALL,
                user.getUserId(),
                refreshToken,
                jwtTokenProvider.getRefreshTokenExpireSeconds()
        );
        return new TokenVO(
                accessToken,
                refreshToken,
                "Bearer",
                jwtTokenProvider.getAccessTokenExpireSeconds(),
                jwtTokenProvider.getRefreshTokenExpireSeconds()
        );
    }

    @Override
    public Boolean updateUserInfo(MallUserUpdateParam mallUser, Long userId) {
        MallUser user = mallUserMapper.selectByPrimaryKey(userId);
        if (user == null) {
            TomatomallException.fail(ServiceResultEnum.DATA_NOT_EXIST.getResult());
        }
        user.setNickName(mallUser.getNickName());
        String emptyMd5 = DigestUtils.md5DigestAsHex("".getBytes(StandardCharsets.UTF_8));
        if (StringUtils.hasText(mallUser.getPasswordMd5())
                && !emptyMd5.equalsIgnoreCase(mallUser.getPasswordMd5())) {
            user.setPasswordMd5(passwordCompatHelper.encode(mallUser.getPasswordMd5()));
        }
        user.setIntroduceSign(mallUser.getIntroduceSign());
        return mallUserMapper.updateByPrimaryKeySelective(user) > 0;
    }

    @Override
    public Boolean logout(Long userId) {
        return logout(userId, null);
    }

    @Override
    public Boolean logout(Long userId, String accessToken) {
        tokenRedisService.deleteRefreshToken(JwtTokenProvider.USER_TYPE_MALL, userId);
        if (StringUtils.hasText(accessToken)) {
            try {
                Claims claims = jwtTokenProvider.parseClaims(accessToken);
                long remainingMs = claims.getExpiration().getTime() - System.currentTimeMillis();
                tokenRedisService.blacklistAccessToken(claims.getId(), remainingMs);
            } catch (JwtException | IllegalArgumentException ignored) {
                // Token already expired or invalid
            }
        }
        return true;
    }

    @Override
    public PageResult getTomatomallUsersPage(PageQueryUtil pageUtil) {
        List<MallUser> mallUsers = mallUserMapper.findMallUserList(pageUtil);
        int total = mallUserMapper.getTotalMallUsers(pageUtil);
        PageResult pageResult = new PageResult(mallUsers, total, pageUtil.getLimit(), pageUtil.getPage());
        return pageResult;
    }

    @Override
    public Boolean lockUsers(Long[] ids, int lockStatus) {
        if (ids.length < 1) {
            return false;
        }
        return mallUserMapper.lockUserBatch(ids, lockStatus) > 0;
    }
}
