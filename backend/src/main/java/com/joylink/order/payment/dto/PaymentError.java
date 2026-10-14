package com.joylink.order.payment.dto;

/** 支付接口稳定错误响应。 */
public record PaymentError(String code, String message, String requestNo) {
}
