package com.joylink.order.cart.exception;

/** 当前请求没有登录用户 Session。 */
public class CartUnauthenticatedException extends RuntimeException {

    public CartUnauthenticatedException() {
        super("authentication is required");
    }
}
