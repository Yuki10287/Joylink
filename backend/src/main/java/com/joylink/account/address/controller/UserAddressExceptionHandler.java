package com.joylink.account.address.controller;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import com.joylink.account.address.dto.AddressError;
import com.joylink.account.address.exception.AddressNotFoundException;
import com.joylink.account.address.exception.AddressUnauthenticatedException;

/** 收货地址接口错误映射。 */
@RestControllerAdvice(assignableTypes = UserAddressController.class)
public class UserAddressExceptionHandler {

    @ExceptionHandler(AddressUnauthenticatedException.class)
    public ResponseEntity<AddressError> unauthenticated() {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(new AddressError("AUTHENTICATION_REQUIRED", "请先登录"));
    }

    @ExceptionHandler(AddressNotFoundException.class)
    public ResponseEntity<AddressError> notFound() {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(new AddressError("ADDRESS_NOT_FOUND", "收货地址不存在"));
    }

    @ExceptionHandler({MethodArgumentNotValidException.class, HttpMessageNotReadableException.class})
    public ResponseEntity<AddressError> invalidRequest() {
        return ResponseEntity.badRequest()
                .body(new AddressError("INVALID_ADDRESS_REQUEST", "收货地址请求参数不符合要求"));
    }
}
