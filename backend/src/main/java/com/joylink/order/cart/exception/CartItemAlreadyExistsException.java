package com.joylink.order.cart.exception;

/** 游戏已经在当前用户的租赁车中。 */
public class CartItemAlreadyExistsException extends RuntimeException {

    public CartItemAlreadyExistsException() {
        super("game is already in the cart");
    }
}
