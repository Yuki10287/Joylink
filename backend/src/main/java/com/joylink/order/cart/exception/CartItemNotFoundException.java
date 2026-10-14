package com.joylink.order.cart.exception;

/** 要移除的游戏不在当前用户租赁车中。 */
public class CartItemNotFoundException extends RuntimeException {

    public CartItemNotFoundException() {
        super("cart item was not found");
    }
}
