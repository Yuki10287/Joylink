package com.joylink.order.dto;

import com.joylink.order.model.OrderStatus;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/** 当前顾客可见的订单详情。 */
public record OrderResponse(
        long id,
        String orderNo,
        OrderStatus status,
        int rentalDays,
        BigDecimal rentAmount,
        BigDecimal depositAmount,
        BigDecimal payableAmount,
        LocalDateTime createdAt,
        OrderAddressResponse shippingAddress,
        List<OrderItemResponse> items,
        List<OrderStatusHistoryResponse> statusHistory,
        ShipmentResponse shipment,
        LocalDateTime receivedAt,
        LocalDateTime returnDueAt) {
}
