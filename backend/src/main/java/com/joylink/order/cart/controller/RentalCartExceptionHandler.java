package com.joylink.order.cart.controller;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import com.joylink.order.cart.dto.CartError;
import com.joylink.order.cart.exception.CartItemAlreadyExistsException;
import com.joylink.order.cart.exception.CartItemNotFoundException;
import com.joylink.order.cart.exception.CartUnauthenticatedException;
import com.joylink.order.cart.exception.GameNotRentableException;
import com.joylink.order.cart.exception.InvalidRentalDaysException;

/**
 * 租赁车接口错误映射。
 *
 * AI 辅助：错误状态和稳定错误码经 Codex 协助整理，并按认证接口风格复核。
 */
@RestControllerAdvice(assignableTypes = RentalCartController.class)
public class RentalCartExceptionHandler {

    @ExceptionHandler(CartUnauthenticatedException.class)
    public ResponseEntity<CartError> unauthenticated() {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(new CartError("AUTHENTICATION_REQUIRED", "请先登录"));
    }

    @ExceptionHandler({InvalidRentalDaysException.class, MethodArgumentNotValidException.class,
            HttpMessageNotReadableException.class})
    public ResponseEntity<CartError> invalidRequest() {
        return ResponseEntity.badRequest()
                .body(new CartError("INVALID_CART_REQUEST", "租赁车请求参数不符合要求"));
    }

    @ExceptionHandler(GameNotRentableException.class)
    public ResponseEntity<CartError> gameNotRentable() {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(new CartError("GAME_NOT_RENTABLE", "该游戏当前不可加入租赁车"));
    }

    @ExceptionHandler(CartItemAlreadyExistsException.class)
    public ResponseEntity<CartError> duplicateItem() {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(new CartError("CART_ITEM_ALREADY_EXISTS", "该游戏已在租赁车中"));
    }

    @ExceptionHandler(CartItemNotFoundException.class)
    public ResponseEntity<CartError> missingItem() {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(new CartError("CART_ITEM_NOT_FOUND", "租赁车中没有该游戏"));
    }
}
