package com.joylink.order.payment.controller;

import com.joylink.order.payment.exception.PaymentOrderNotFoundException;
import com.joylink.order.payment.exception.PaymentOrderStateException;
import com.joylink.order.payment.exception.PaymentRequestConflictException;
import com.joylink.order.payment.exception.PaymentUnauthenticatedException;
import com.joylink.shared.error.ErrorCode;
import com.joylink.shared.web.ApiError;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** 模拟支付接口的稳定错误映射。 */
@org.springframework.core.annotation.Order(0)
@RestControllerAdvice(assignableTypes = PaymentController.class)
public class PaymentExceptionHandler {

    @ExceptionHandler(PaymentUnauthenticatedException.class)
    public ResponseEntity<ApiError> unauthenticated() {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(new ApiError(ErrorCode.AUTHENTICATION_REQUIRED, "请先登录", null));
    }

    @ExceptionHandler({MethodArgumentNotValidException.class, HttpMessageNotReadableException.class,
            IllegalArgumentException.class})
    public ResponseEntity<ApiError> invalidRequest() {
        return ResponseEntity.badRequest()
                .body(new ApiError(ErrorCode.INVALID_PAYMENT_REQUEST, "支付请求参数不符合要求", null));
    }

    @ExceptionHandler(PaymentOrderNotFoundException.class)
    public ResponseEntity<ApiError> orderNotFound() {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(new ApiError(ErrorCode.ORDER_NOT_FOUND, "订单不存在", null));
    }

    @ExceptionHandler(PaymentRequestConflictException.class)
    public ResponseEntity<ApiError> requestConflict() {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(new ApiError(ErrorCode.PAYMENT_REQUEST_CONFLICT, "支付请求号与已有支付记录冲突", null));
    }

    @ExceptionHandler(PaymentOrderStateException.class)
    public ResponseEntity<ApiError> orderStateConflict() {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(new ApiError(ErrorCode.PAYMENT_ORDER_STATE_CONFLICT, "订单当前状态不能支付", null));
    }
}
