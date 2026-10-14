package com.joylink.order.payment.dto;

import com.joylink.order.model.OrderStatus;
import com.joylink.order.payment.model.PaymentStatus;
import java.math.BigDecimal;

/** 模拟支付结果及订单状态快照。 */
public record PaymentResponse(
        long orderId,
        String orderNo,
        String requestNo,
        PaymentStatus paymentStatus,
        OrderStatus orderStatus,
        BigDecimal amount) {
}
