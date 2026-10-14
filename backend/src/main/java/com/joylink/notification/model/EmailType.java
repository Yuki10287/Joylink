package com.joylink.notification.model;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.fasterxml.jackson.annotation.JsonValue;

/** Stable API/database codes; never persist ordinal values. */
public enum EmailType {
    PAYMENT_SUCCESS("PAYMENT_SUCCESS"),
    SHIPMENT_CONFIRMATION("SHIPMENT_CONFIRMATION"),
    RETURN_CONFIRMATION("RETURN_CONFIRMATION");

    @EnumValue
    private final String code;

    EmailType(String code) { this.code = code; }

    @JsonValue
    public String getCode() { return code; }
}
