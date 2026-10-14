package com.joylink.order.payment.service;

import com.joylink.order.payment.dto.PaymentResponse;
import com.joylink.shared.error.ErrorCode;

/** 服务层保留“失败记录已提交”的结果，避免用异常回滚失败尝试。 */
public record PaymentResult(
        boolean success,
        PaymentResponse response,
        ErrorCode failureCode,
        String failureMessage) {

    public static PaymentResult success(PaymentResponse response) {
        return new PaymentResult(true, response, null, null);
    }

    public static PaymentResult failure(PaymentResponse response, ErrorCode code, String message) {
        return new PaymentResult(false, response, code, message);
    }
}
