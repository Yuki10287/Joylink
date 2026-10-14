package com.joylink.account.auth.controller;

import com.joylink.account.auth.dto.AuthError;
import com.joylink.account.auth.exception.AuthenticationRequiredException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class SessionExceptionHandler {
    @ExceptionHandler(com.joylink.account.auth.exception.AdminRequiredException.class)
    public ResponseEntity<AuthError> forbidden() {
        return ResponseEntity.status(403)
                .body(new AuthError("ADMIN_REQUIRED", "此操作需要管理员权限"));
    }

    @ExceptionHandler(AuthenticationRequiredException.class)
    public ResponseEntity<AuthError> unauthenticated() {
        return ResponseEntity.status(401)
                .body(new AuthError("AUTHENTICATION_REQUIRED", "登录状态已失效，请重新登录"));
    }
}
