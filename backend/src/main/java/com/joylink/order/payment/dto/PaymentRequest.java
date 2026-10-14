package com.joylink.order.payment.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** 模拟支付请求；同一订单重试时应复用同一个请求号。 */
public record PaymentRequest(
        @NotBlank @Size(max = 64) String requestNo) {
}
