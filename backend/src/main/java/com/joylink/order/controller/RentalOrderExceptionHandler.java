package com.joylink.order.controller;

import com.joylink.order.exception.EmptyCartException;
import com.joylink.order.exception.InvalidOrderRequestException;
import com.joylink.order.exception.OrderAddressNotFoundException;
import com.joylink.order.exception.OrderGameNotRentableException;
import com.joylink.order.exception.OrderNotFoundException;
import com.joylink.order.exception.OrderUnauthenticatedException;
import com.joylink.shared.error.ErrorCode;
import com.joylink.shared.web.ApiError;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** 订单接口稳定错误映射。 */
@org.springframework.core.annotation.Order(0)
@RestControllerAdvice(assignableTypes = {RentalOrderController.class,
        com.joylink.order.shipment.controller.AdminOrderController.class})
public class RentalOrderExceptionHandler {
    @ExceptionHandler(com.joylink.order.exception.ReceiptStateException.class)
    public ResponseEntity<ApiError> receiptConflict() {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(new ApiError(ErrorCode.RECEIPT_STATE_CONFLICT, "当前订单状态不允许确认收货"));
    }

    @ExceptionHandler(com.joylink.order.shipment.exception.ShipmentStateException.class)
    public ResponseEntity<ApiError> shipmentConflict() {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(new ApiError(ErrorCode.SHIPMENT_STATE_CONFLICT, "订单状态或物流信息不允许本次发货"));
    }

    @ExceptionHandler(OrderUnauthenticatedException.class)
    public ResponseEntity<ApiError> unauthenticated() {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(new ApiError(ErrorCode.AUTHENTICATION_REQUIRED, "请先登录"));
    }

    @ExceptionHandler({InvalidOrderRequestException.class, MethodArgumentNotValidException.class,
            HttpMessageNotReadableException.class,
            org.springframework.web.method.annotation.MethodArgumentTypeMismatchException.class})
    public ResponseEntity<ApiError> invalidRequest() {
        return ResponseEntity.badRequest()
                .body(new ApiError(ErrorCode.INVALID_ORDER_REQUEST, "订单请求参数不符合要求"));
    }

    @ExceptionHandler(OrderAddressNotFoundException.class)
    public ResponseEntity<ApiError> addressNotFound() {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(new ApiError(ErrorCode.ADDRESS_NOT_FOUND, "收货地址不存在"));
    }

    @ExceptionHandler(OrderNotFoundException.class)
    public ResponseEntity<ApiError> orderNotFound() {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(new ApiError(ErrorCode.ORDER_NOT_FOUND, "订单不存在"));
    }

    @ExceptionHandler(EmptyCartException.class)
    public ResponseEntity<ApiError> emptyCart() {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(new ApiError(ErrorCode.EMPTY_CART, "租赁车为空"));
    }

    @ExceptionHandler(OrderGameNotRentableException.class)
    public ResponseEntity<ApiError> gameNotRentable() {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(new ApiError(ErrorCode.GAME_NOT_RENTABLE, "租赁车中有游戏当前不可下单"));
    }
}
