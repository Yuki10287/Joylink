package com.joylink.order.payment.model;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.fasterxml.jackson.annotation.JsonValue;

/** Stable API/database codes; never persist ordinal values. */
public enum PaymentStatus {
    PENDING("PENDING"),
    SUCCESS("SUCCESS"),
    FAILED("FAILED");

    @EnumValue
    private final String code;

    PaymentStatus(String code) { this.code = code; }

    @JsonValue
    public String getCode() { return code; }
}
