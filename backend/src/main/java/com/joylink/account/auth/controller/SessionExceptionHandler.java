package com.joylink.account.auth.controller;

import com.joylink.account.auth.exception.AuthenticationRequiredException;
import com.joylink.shared.error.ErrorCode;
import com.joylink.shared.web.ApiError;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@org.springframework.core.annotation.Order(0)
@RestControllerAdvice
public class SessionExceptionHandler {
    @ExceptionHandler(com.joylink.account.auth.exception.AdminRequiredException.class)
    public ResponseEntity<ApiError> forbidden() {
        return ResponseEntity.status(403)
                .body(new ApiError(ErrorCode.ADMIN_REQUIRED, "此操作需要管理员权限"));
    }

    @ExceptionHandler(AuthenticationRequiredException.class)
    public ResponseEntity<ApiError> unauthenticated() {
        return ResponseEntity.status(401)
                .body(new ApiError(ErrorCode.AUTHENTICATION_REQUIRED, "登录状态已失效，请重新登录"));
    }
}
