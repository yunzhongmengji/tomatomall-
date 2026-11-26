package com.tomatomall.service.impl;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import com.tomatomall.api.mall.vo.TokenVO;
import com.tomatomall.common.TomatomallException;
import com.tomatomall.common.ServiceResultEnum;
import com.tomatomall.dao.AdminUserMapper;
import com.tomatomall.entity.AdminUser;
import com.tomatomall.security.JwtTokenProvider;
import com.tomatomall.security.PasswordCompatHelper;
import com.tomatomall.security.TokenRedisService;
import com.tomatomall.service.AdminUserService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import javax.annotation.Resource;
import java.util.Collections;
import java.util.List;

@Service
public class AdminUserServiceImpl implements AdminUserService {

    private static final Logger logger = LoggerFactory.getLogger(AdminUserServiceImpl.class);

    @Resource
    private AdminUserMapper adminUserMapper;

    @Resource
    private PasswordCompatHelper passwordCompatHelper;

    @Resource
    private JwtTokenProvider jwtTokenProvider;

    @Resource
    private TokenRedisService tokenRedisService;

    @Override
    public String login(String userName, String password) {
        TokenVO tokenVO = loginWithDualToken(userName, password);
        return tokenVO.getAccessToken();
    }

    @Override
    public TokenVO loginWithDualToken(String userName, String rawPassword) {
        AdminUser loginAdminUser = adminUserMapper.selectByLoginUserName(userName);
        if (loginAdminUser == null
                || (loginAdminUser.getLocked() != null && loginAdminUser.getLocked() != 0)
                || !passwordCompatHelper.matches(rawPassword, loginAdminUser.getLoginPassword())) {
            TomatomallException.fail(ServiceResultEnum.LOGIN_ERROR.getResult());
        }
        // Lazily upgrade legacy MD5 password to BCrypt if column supports it
        if (!passwordCompatHelper.isBcryptHash(loginAdminUser.getLoginPassword())) {
            try {
                AdminUser upgrade = new AdminUser();
                upgrade.setAdminUserId(loginAdminUser.getAdminUserId());
                upgrade.setLoginPassword(passwordCompatHelper.encode(rawPassword));
                adminUserMapper.updateByPrimaryKeySelective(upgrade);
            } catch (Exception ex) {
                logger.warn("Skipped lazy BCrypt upgrade for adminUserId={}: {}", loginAdminUser.getAdminUserId(), ex.getMessage());
            }
        }
        List<String> roles = Collections.singletonList(JwtTokenProvider.ROLE_ADMIN);
        String accessToken = jwtTokenProvider.generateAccessToken(
                loginAdminUser.getAdminUserId(), loginAdminUser.getLoginUserName(), JwtTokenProvider.USER_TYPE_ADMIN, roles);
        String refreshToken = jwtTokenProvider.generateRefreshToken(
                loginAdminUser.getAdminUserId(), loginAdminUser.getLoginUserName(), JwtTokenProvider.USER_TYPE_ADMIN, roles);

        tokenRedisService.saveRefreshToken(
                JwtTokenProvider.USER_TYPE_ADMIN,
                loginAdminUser.getAdminUserId(),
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
    public AdminUser getUserDetailById(Long loginUserId) {
        return adminUserMapper.selectByPrimaryKey(loginUserId);
    }

    @Override
    public Boolean updatePassword(Long loginUserId, String originalPassword, String newPassword) {
        AdminUser adminUser = adminUserMapper.selectByPrimaryKey(loginUserId);
        if (adminUser != null) {
            if (passwordCompatHelper.matches(originalPassword, adminUser.getLoginPassword())) {
                adminUser.setLoginPassword(passwordCompatHelper.encode(newPassword));
                if (adminUserMapper.updateByPrimaryKeySelective(adminUser) > 0) {
                    tokenRedisService.deleteRefreshToken(JwtTokenProvider.USER_TYPE_ADMIN, loginUserId);
                    return true;
                }
            }
        }
        return false;
    }

    @Override
    public Boolean updateName(Long loginUserId, String loginUserName, String nickName) {
        AdminUser adminUser = adminUserMapper.selectByPrimaryKey(loginUserId);
        if (adminUser != null) {
            adminUser.setLoginUserName(loginUserName);
            adminUser.setNickName(nickName);
            return adminUserMapper.updateByPrimaryKeySelective(adminUser) > 0;
        }
        return false;
    }

    @Override
    public Boolean logout(Long adminUserId) {
        return logout(adminUserId, null);
    }

    @Override
    public Boolean logout(Long adminUserId, String accessToken) {
        tokenRedisService.deleteRefreshToken(JwtTokenProvider.USER_TYPE_ADMIN, adminUserId);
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
}
