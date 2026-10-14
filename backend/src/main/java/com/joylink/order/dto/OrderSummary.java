package com.joylink.order.dto;

import com.joylink.order.model.OrderStatus;
import com.joylink.order.model.RentalOrder;
import java.math.BigDecimal;
import java.time.LocalDateTime;

public record OrderSummary(long id, String orderNo, OrderStatus status, int rentalDays,
        BigDecimal payableAmount, LocalDateTime createdAt) {
    public static OrderSummary from(RentalOrder order) {
        return new OrderSummary(order.getId(), order.getOrderNo(), order.getStatus(),
                order.getRentalDays(), order.getPayableAmount(), order.getCreatedAt());
    }
}
