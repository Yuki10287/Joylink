package com.joylink.order.cart.exception;

/** 游戏不存在，或已下架、软删除、分类停用。 */
public class GameNotRentableException extends RuntimeException {

    public GameNotRentableException() {
        super("game is not available for rental");
    }
}
