package com.joylink.order.model;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.fasterxml.jackson.annotation.JsonValue;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** Stable API/database codes; never persist ordinal values. */
@Getter
@RequiredArgsConstructor
public enum OrderStatus {
    PENDING_PAYMENT("PENDING_PAYMENT"),
    PENDING_SHIPMENT("PENDING_SHIPMENT"),
    SHIPPED("SHIPPED"),
    RENTING("RENTING"),
    RETURN_REQUESTED("RETURN_REQUESTED"),
    COMPLETED("COMPLETED"),
    CANCELLED("CANCELLED");

    @EnumValue
    @JsonValue
    private final String code;
}
