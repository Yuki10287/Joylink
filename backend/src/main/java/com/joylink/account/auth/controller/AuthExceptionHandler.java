package com.joylink.account.auth.controller;

import com.joylink.account.auth.exception.EmailAlreadyRegisteredException;
import com.joylink.account.auth.exception.InvalidAuthInputException;
import com.joylink.account.auth.exception.InvalidCredentialsException;
import com.joylink.shared.error.ErrorCode;
import com.joylink.shared.web.ApiError;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * 认证接口错误映射。
 *
 * AI 辅助：错误码映射经 Codex 协助整理，项目使用者确认登录失败不区分邮箱是否存在。
 */
@org.springframework.core.annotation.Order(0)
@RestControllerAdvice(assignableTypes = AuthController.class)
public class AuthExceptionHandler {

    @ExceptionHandler(EmailAlreadyRegisteredException.class)
    public ResponseEntity<ApiError> duplicateEmail() {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(new ApiError(ErrorCode.EMAIL_ALREADY_REGISTERED, "该邮箱已注册"));
    }

    @ExceptionHandler(InvalidCredentialsException.class)
    public ResponseEntity<ApiError> invalidCredentials() {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(new ApiError(ErrorCode.INVALID_CREDENTIALS, "邮箱或密码错误"));
    }

    @ExceptionHandler({InvalidAuthInputException.class, MethodArgumentNotValidException.class,
            HttpMessageNotReadableException.class})
    public ResponseEntity<ApiError> invalidRequest() {
        return ResponseEntity.badRequest()
                .body(new ApiError(ErrorCode.INVALID_REQUEST, "请求参数不符合要求"));
    }
}
