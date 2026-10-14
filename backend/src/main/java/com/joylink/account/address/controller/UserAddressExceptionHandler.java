package com.joylink.account.address.controller;

import com.joylink.account.address.exception.AddressNotFoundException;
import com.joylink.account.address.exception.AddressUnauthenticatedException;
import com.joylink.shared.error.ErrorCode;
import com.joylink.shared.web.ApiError;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** 收货地址接口错误映射。 */
@org.springframework.core.annotation.Order(0)
@RestControllerAdvice(assignableTypes = UserAddressController.class)
public class UserAddressExceptionHandler {

    @ExceptionHandler(AddressUnauthenticatedException.class)
    public ResponseEntity<ApiError> unauthenticated() {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(new ApiError(ErrorCode.AUTHENTICATION_REQUIRED, "请先登录"));
    }

    @ExceptionHandler(AddressNotFoundException.class)
    public ResponseEntity<ApiError> notFound() {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(new ApiError(ErrorCode.ADDRESS_NOT_FOUND, "收货地址不存在"));
    }

    @ExceptionHandler({MethodArgumentNotValidException.class, HttpMessageNotReadableException.class})
    public ResponseEntity<ApiError> invalidRequest() {
        return ResponseEntity.badRequest()
                .body(new ApiError(ErrorCode.INVALID_ADDRESS_REQUEST, "收货地址请求参数不符合要求"));
    }
}
