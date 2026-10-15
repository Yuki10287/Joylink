package com.joylink.order.service;

import com.joylink.order.dto.CartView;
import com.joylink.order.dto.RentalDaysRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;

public interface CartService {
    CartView get(long customerId);
    CartView add(long customerId, long authVersion, @Positive long gameId);
    CartView remove(long customerId, long authVersion, @Positive long gameId);
    CartView changeRentalDays(long customerId, long authVersion, @Valid RentalDaysRequest request);
}
