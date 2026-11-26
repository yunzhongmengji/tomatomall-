package com.tomatomall.security;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Data
@Component
@ConfigurationProperties(prefix = "tomatomall.jwt")
public class JwtProperties {

    private String secret;

    private long accessTokenExpireSeconds = 1800L;

    private long refreshTokenExpireSeconds = 604800L;
}
