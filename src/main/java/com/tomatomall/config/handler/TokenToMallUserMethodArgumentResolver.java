package com.tomatomall.config.handler;

import com.tomatomall.common.TomatomallException;
import com.tomatomall.common.ServiceResultEnum;
import com.tomatomall.config.annotation.TokenToMallUser;
import com.tomatomall.dao.MallUserMapper;
import com.tomatomall.entity.MallUser;
import com.tomatomall.security.JwtTokenProvider;
import com.tomatomall.security.LoginUserPrincipal;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.MethodParameter;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

import javax.servlet.http.HttpServletRequest;
import java.io.IOException;

@Component
public class TokenToMallUserMethodArgumentResolver implements HandlerMethodArgumentResolver {

    @Autowired
    private MallUserMapper mallUserMapper;

    public TokenToMallUserMethodArgumentResolver() {
    }

    public boolean supportsParameter(MethodParameter parameter) {
        return parameter.hasParameterAnnotation(TokenToMallUser.class);
    }

    public Object resolveArgument(MethodParameter parameter, ModelAndViewContainer mavContainer, NativeWebRequest webRequest, WebDataBinderFactory binderFactory) {
        TokenToMallUser annotation = parameter.getParameterAnnotation(TokenToMallUser.class);
        if (annotation != null) {
            Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
            if (authentication != null && authentication.getPrincipal() instanceof LoginUserPrincipal) {
                LoginUserPrincipal principal = (LoginUserPrincipal) authentication.getPrincipal();
                if (JwtTokenProvider.USER_TYPE_MALL.equals(principal.getUserType())) {
                    MallUser mallUser = mallUserMapper.selectByPrimaryKey(principal.getUserId());
                    if (mallUser == null) {
                        TomatomallException.fail(ServiceResultEnum.USER_NULL_ERROR.getResult());
                    }
                    if (mallUser.getLockedFlag().intValue() == 1) {
                        TomatomallException.fail(ServiceResultEnum.LOGIN_USER_LOCKED_ERROR.getResult());
                    }
                    return mallUser;
                }
            }
            if (!annotation.required()) {
                return null;
            }
            TomatomallException.fail(ServiceResultEnum.NOT_LOGIN_ERROR.getResult());
        }
        return null;
    }

    public static byte[] getRequestPostBytes(HttpServletRequest request)
            throws IOException {
        int contentLength = request.getContentLength();
        if (contentLength < 0) {
            return null;
        }
        byte buffer[] = new byte[contentLength];
        for (int i = 0; i < contentLength; ) {
            int readlen = request.getInputStream().read(buffer, i,
                    contentLength - i);
            if (readlen == -1) {
                break;
            }
            i += readlen;
        }
        return buffer;
    }

}
