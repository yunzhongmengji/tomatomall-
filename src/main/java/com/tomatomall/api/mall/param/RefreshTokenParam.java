package com.tomatomall.api.mall.param;

import io.swagger.annotations.ApiModelProperty;
import lombok.Data;

import javax.validation.constraints.NotEmpty;
import java.io.Serializable;

@Data
public class RefreshTokenParam implements Serializable {

    @ApiModelProperty("长效 RefreshToken")
    @NotEmpty(message = "refreshToken不能为空")
    private String refreshToken;
}
