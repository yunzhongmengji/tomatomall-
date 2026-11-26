package com.tomatomall.config.handler;

import com.tomatomall.common.TomatomallException;
import com.tomatomall.common.ServiceResultEnum;
import com.tomatomall.config.annotation.TokenToAdminUser;
import com.tomatomall.entity.AdminUserToken;
import com.tomatomall.security.JwtTokenProvider;
import com.tomatomall.security.LoginUserPrincipal;
import org.springframework.core.MethodParameter;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

import java.util.Date;

@Component
public class TokenToAdminUserMethodArgumentResolver implements HandlerMethodArgumentResolver {

    public TokenToAdminUserMethodArgumentResolver() {
    }

    public boolean supportsParameter(MethodParameter parameter) {
        return parameter.hasParameterAnnotation(TokenToAdminUser.class);
    }

    public Object resolveArgument(MethodParameter parameter, ModelAndViewContainer mavContainer, NativeWebRequest webRequest, WebDataBinderFactory binderFactory) {
        if (parameter.getParameterAnnotation(TokenToAdminUser.class) instanceof TokenToAdminUser) {
            Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
            if (authentication != null && authentication.getPrincipal() instanceof LoginUserPrincipal) {
                LoginUserPrincipal principal = (LoginUserPrincipal) authentication.getPrincipal();
                if (JwtTokenProvider.USER_TYPE_ADMIN.equals(principal.getUserType())) {
                    AdminUserToken adminUserToken = new AdminUserToken();
                    adminUserToken.setAdminUserId(principal.getUserId());
                    adminUserToken.setToken(principal.getRawToken());
                    adminUserToken.setExpireTime(new Date(principal.getExpireTimeMs()));
                    return adminUserToken;
                }
            }
            TomatomallException.fail(ServiceResultEnum.ADMIN_NOT_LOGIN_ERROR.getResult());
        }
        return null;
    }

}
