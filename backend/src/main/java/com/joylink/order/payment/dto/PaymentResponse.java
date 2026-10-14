package com.joylink.order.payment.dto;

import java.math.BigDecimal;

/** 模拟支付结果及订单状态快照。 */
public record PaymentResponse(
        long orderId,
        String orderNo,
        String requestNo,
        String paymentStatus,
        String orderStatus,
        BigDecimal amount) {
}
