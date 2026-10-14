package com.joylink.shared.web;

import com.joylink.notification.exception.ShipmentEmailNotFoundException;
import com.joylink.shared.error.ErrorCode;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@RestControllerAdvice
@Order(Ordered.LOWEST_PRECEDENCE)
public class ApiExceptionHandler {
    @ExceptionHandler(com.joylink.catalog.exception.GameNotFoundException.class)
    public ResponseEntity<ApiError> missingGame() {
        return ResponseEntity.status(404).body(new ApiError(ErrorCode.GAME_NOT_FOUND, "游戏不存在或当前不可用"));
    }
    @ExceptionHandler(ShipmentEmailNotFoundException.class)
    public ResponseEntity<ApiError> missingEmail() {
        return ResponseEntity.status(404).body(new ApiError(ErrorCode.SHIPMENT_EMAIL_NOT_FOUND, "发货邮件不存在"));
    }
    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentNotValidException.class,
            MethodArgumentTypeMismatchException.class, org.springframework.web.bind.MissingServletRequestParameterException.class})
    public ResponseEntity<ApiError> invalidInput() {
        return ResponseEntity.badRequest().body(new ApiError(ErrorCode.INVALID_REQUEST, "请求参数不符合要求"));
    }
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiError> internalFailure(Exception failure) {
        if (failure instanceof org.springframework.web.ErrorResponse protocolError) {
            return ResponseEntity.status(protocolError.getStatusCode())
                    .headers(protocolError.getHeaders())
                    .body(new ApiError(ErrorCode.INVALID_REQUEST, "请求路径、方法或内容格式不符合要求"));
        }
        org.slf4j.LoggerFactory.getLogger(ApiExceptionHandler.class).error("Request failed: {}", failure.getClass().getName());
        return ResponseEntity.internalServerError().body(new ApiError(ErrorCode.INTERNAL_ERROR, "操作失败，请稍后重试"));
    }
}
