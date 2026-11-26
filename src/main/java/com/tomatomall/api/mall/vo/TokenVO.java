package com.tomatomall.api.mall.vo;

import io.swagger.annotations.ApiModelProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class TokenVO implements Serializable {

    @ApiModelProperty("短效访问令牌")
    private String accessToken;

    @ApiModelProperty("长效刷新令牌")
    private String refreshToken;

    @ApiModelProperty("令牌类型")
    private String tokenType;

    @ApiModelProperty("AccessToken 有效期(秒)")
    private Long expiresIn;

    @ApiModelProperty("RefreshToken 有效期(秒)")
    private Long refreshExpiresIn;
}
