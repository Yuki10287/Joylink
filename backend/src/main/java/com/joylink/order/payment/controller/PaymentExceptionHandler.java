package com.joylink.order.payment.controller;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import com.joylink.order.payment.dto.PaymentError;
import com.joylink.order.payment.exception.PaymentOrderNotFoundException;
import com.joylink.order.payment.exception.PaymentOrderStateException;
import com.joylink.order.payment.exception.PaymentRequestConflictException;
import com.joylink.order.payment.exception.PaymentUnauthenticatedException;

/** 模拟支付接口的稳定错误映射。 */
@RestControllerAdvice(assignableTypes = PaymentController.class)
public class PaymentExceptionHandler {

    @ExceptionHandler(PaymentUnauthenticatedException.class)
    public ResponseEntity<PaymentError> unauthenticated() {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(new PaymentError("AUTHENTICATION_REQUIRED", "请先登录", null));
    }

    @ExceptionHandler({MethodArgumentNotValidException.class, HttpMessageNotReadableException.class,
            IllegalArgumentException.class})
    public ResponseEntity<PaymentError> invalidRequest() {
        return ResponseEntity.badRequest()
                .body(new PaymentError("INVALID_PAYMENT_REQUEST", "支付请求参数不符合要求", null));
    }

    @ExceptionHandler(PaymentOrderNotFoundException.class)
    public ResponseEntity<PaymentError> orderNotFound() {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(new PaymentError("ORDER_NOT_FOUND", "订单不存在", null));
    }

    @ExceptionHandler(PaymentRequestConflictException.class)
    public ResponseEntity<PaymentError> requestConflict() {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(new PaymentError("PAYMENT_REQUEST_CONFLICT", "支付请求号与已有支付记录冲突", null));
    }

    @ExceptionHandler(PaymentOrderStateException.class)
    public ResponseEntity<PaymentError> orderStateConflict() {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(new PaymentError("PAYMENT_ORDER_STATE_CONFLICT", "订单当前状态不能支付", null));
    }
}
