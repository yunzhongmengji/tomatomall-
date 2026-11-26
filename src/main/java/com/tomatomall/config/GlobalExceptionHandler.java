package com.tomatomall.config;

import com.tomatomall.common.ServiceResultEnum;
import com.tomatomall.common.TomatomallException;
import com.tomatomall.util.Result;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.BindException;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import javax.servlet.http.HttpServletRequest;
import java.util.Objects;

/**
 * Tomatomall 线上书城全局异常处理
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger logger = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<Result<Void>> handleAuthenticationException(AuthenticationException e) {
        Result<Void> result = new Result<>(401, ServiceResultEnum.NOT_LOGIN_ERROR.getResult());
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(result);
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<Result<Void>> handleAccessDeniedException(AccessDeniedException e) {
        Result<Void> result = new Result<>(403, ServiceResultEnum.NO_PERMISSION_ERROR.getResult());
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(result);
    }

    @ExceptionHandler(BindException.class)
    public Result<Void> bindException(BindException e) {
        BindingResult bindingResult = e.getBindingResult();
        String message = bindingResult.getFieldError() != null
                ? Objects.requireNonNull(bindingResult.getFieldError()).getDefaultMessage()
                : ServiceResultEnum.PARAM_ERROR.getResult();
        return new Result<>(510, message);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public Result<Void> methodArgumentNotValidException(MethodArgumentNotValidException e) {
        BindingResult bindingResult = e.getBindingResult();
        String message = bindingResult.getFieldError() != null
                ? Objects.requireNonNull(bindingResult.getFieldError()).getDefaultMessage()
                : ServiceResultEnum.PARAM_ERROR.getResult();
        return new Result<>(510, message);
    }

    @ExceptionHandler(TomatomallException.class)
    public Result<Void> handleBusinessException(TomatomallException e) {
        String message = e.getMessage();
        int code = 500;
        if (ServiceResultEnum.NOT_LOGIN_ERROR.getResult().equals(message)
                || ServiceResultEnum.TOKEN_EXPIRE_ERROR.getResult().equals(message)) {
            code = 416;
        } else if (ServiceResultEnum.ADMIN_NOT_LOGIN_ERROR.getResult().equals(message)
                || ServiceResultEnum.ADMIN_TOKEN_EXPIRE_ERROR.getResult().equals(message)) {
            code = 419;
        } else if (message != null && message.contains("重复提交")) {
            code = 429;
        } else if (ServiceResultEnum.SHOPPING_ITEM_COUNT_ERROR.getResult().equals(message)
                || ServiceResultEnum.ORDER_STATUS_ERROR.getResult().equals(message)) {
            code = 409;
        } else if (ServiceResultEnum.NO_PERMISSION_ERROR.getResult().equals(message)
                || ServiceResultEnum.REQUEST_FORBIDEN_ERROR.getResult().equals(message)) {
            code = 403;
        }
        return new Result<>(code, message);
    }

    @ExceptionHandler(Exception.class)
    public Result<Void> handleException(Exception e, HttpServletRequest req) {
        logger.error("Unhandled exception on path {}", req.getRequestURI(), e);
        return new Result<>(500, "系统繁忙，请稍后重试");
    }
}
