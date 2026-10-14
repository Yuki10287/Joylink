package com.joylink.order.cart.exception;

/** 租期不在系统支持的范围内。 */
public class InvalidRentalDaysException extends RuntimeException {

    public InvalidRentalDaysException() {
        super("rental days must be 3, 7, or 14");
    }
}
