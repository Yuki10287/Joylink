package com.joylink.order.service;

import com.joylink.order.dto.OrderPage;
import com.joylink.order.dto.OrderResponse;

/** Public business contract. */
public interface RentalOrderService {
    OrderResponse create(long userId, long addressId);
    OrderPage list(long userId, int page, int size);
    OrderResponse getById(long userId, long orderId);
    OrderResponse confirmReceipt(long userId, long orderId);
}
