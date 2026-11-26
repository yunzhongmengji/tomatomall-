package com.tomatomall.api.mall;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import com.tomatomall.api.mall.param.RefreshTokenParam;
import com.tomatomall.api.mall.vo.TokenVO;
import com.tomatomall.common.ServiceResultEnum;
import com.tomatomall.security.JwtTokenProvider;
import com.tomatomall.security.TokenRedisService;
import com.tomatomall.util.Result;
import com.tomatomall.util.ResultGenerator;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.annotation.Resource;
import javax.validation.Valid;
import java.util.List;

@RestController
@Api(value = "v1", tags = "0.认证与双Token刷新接口")
@RequestMapping("/api/v1/auth")
public class AuthAPI {

    @Resource
    private JwtTokenProvider jwtTokenProvider;

    @Resource
    private TokenRedisService tokenRedisService;

    @PostMapping("/refresh")
    @ApiOperation(value = "刷新 AccessToken", notes = "校验 Redis 中的 RefreshToken 并签发新的 AccessToken")
    public Result<TokenVO> refresh(@RequestBody @Valid RefreshTokenParam param) {
        String refreshToken = param.getRefreshToken();
        try {
            Claims claims = jwtTokenProvider.parseClaims(refreshToken);
            if (!JwtTokenProvider.TOKEN_TYPE_REFRESH.equals(jwtTokenProvider.getTokenType(claims))) {
                return ResultGenerator.genFailResult(ServiceResultEnum.TOKEN_EXPIRE_ERROR.getResult());
            }
            Long userId = jwtTokenProvider.getUserId(claims);
            String userType = jwtTokenProvider.getUserType(claims);
            String username = claims.getSubject();
            List<String> roles = jwtTokenProvider.getRoles(claims);

            String cachedRefreshToken = tokenRedisService.getRefreshToken(userType, userId);
            if (!StringUtils.hasText(cachedRefreshToken) || !cachedRefreshToken.equals(refreshToken)) {
                return ResultGenerator.genFailResult(ServiceResultEnum.TOKEN_EXPIRE_ERROR.getResult());
            }

            String newAccessToken = jwtTokenProvider.generateAccessToken(userId, username, userType, roles);
            TokenVO tokenVO = new TokenVO(
                    newAccessToken,
                    refreshToken,
                    "Bearer",
                    jwtTokenProvider.getAccessTokenExpireSeconds(),
                    jwtTokenProvider.getRefreshTokenExpireSeconds()
            );
            return ResultGenerator.genSuccessResult(tokenVO);
        } catch (JwtException | IllegalArgumentException ex) {
            return ResultGenerator.genFailResult(ServiceResultEnum.TOKEN_EXPIRE_ERROR.getResult());
        }
    }
}
