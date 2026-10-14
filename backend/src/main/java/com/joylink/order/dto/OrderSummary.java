package com.joylink.order.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import com.joylink.order.model.RentalOrder;

public record OrderSummary(long id, String orderNo, String status, int rentalDays,
        BigDecimal payableAmount, LocalDateTime createdAt) {
    public static OrderSummary from(RentalOrder order) {
        return new OrderSummary(order.getId(), order.getOrderNo(), order.getStatus(),
                order.getRentalDays(), order.getPayableAmount(), order.getCreatedAt());
    }
}
