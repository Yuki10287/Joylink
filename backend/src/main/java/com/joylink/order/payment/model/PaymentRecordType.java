package com.joylink.order.payment.model;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.fasterxml.jackson.annotation.JsonValue;

/** Stable API/database codes; never persist ordinal values. */
public enum PaymentRecordType {
    PAYMENT("PAYMENT"),
    CANCELLATION_REFUND("CANCELLATION_REFUND"),
    DEPOSIT_REFUND("DEPOSIT_REFUND");

    @EnumValue
    private final String code;

    PaymentRecordType(String code) { this.code = code; }

    @JsonValue
    public String getCode() { return code; }
}
