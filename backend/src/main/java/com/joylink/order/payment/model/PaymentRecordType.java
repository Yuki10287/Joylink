package com.joylink.order.payment.model;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.fasterxml.jackson.annotation.JsonValue;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** Stable API/database codes; never persist ordinal values. */
@Getter
@RequiredArgsConstructor
public enum PaymentRecordType {
    PAYMENT("PAYMENT"),
    CANCELLATION_REFUND("CANCELLATION_REFUND"),
    DEPOSIT_REFUND("DEPOSIT_REFUND");

    @EnumValue
    @JsonValue
    private final String code;
}
