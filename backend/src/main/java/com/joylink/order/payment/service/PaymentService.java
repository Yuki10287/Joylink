package com.joylink.order.payment.service;

/** Public business contract. */
public interface PaymentService {
    String requestNo(long userId, long orderId);
    PaymentResult pay(long userId, long orderId, String requestNo);
}
