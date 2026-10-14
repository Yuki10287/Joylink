package com.joylink.order.cart.service;

import com.joylink.order.cart.dto.CartResponse;

/** Public business contract. */
public interface RentalCartService {
    CartResponse getCart(long userId);
    CartResponse updateRentalDays(long userId, Integer rentalDays);
    CartResponse addItem(long userId, long gameId);
    CartResponse removeItem(long userId, long gameId);
}
