package com.joylink.notification.model;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.fasterxml.jackson.annotation.JsonValue;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** Stable API/database codes; never persist ordinal values. */
@Getter
@RequiredArgsConstructor
public enum EmailType {
    PAYMENT_SUCCESS("PAYMENT_SUCCESS"),
    SHIPMENT_CONFIRMATION("SHIPMENT_CONFIRMATION"),
    RETURN_CONFIRMATION("RETURN_CONFIRMATION");

    @EnumValue
    @JsonValue
    private final String code;
}
