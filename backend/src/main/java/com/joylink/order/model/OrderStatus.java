package com.joylink.order.model;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.fasterxml.jackson.annotation.JsonValue;

/** Stable API/database codes; never persist ordinal values. */
public enum OrderStatus {
    PENDING_PAYMENT("PENDING_PAYMENT"),
    PENDING_SHIPMENT("PENDING_SHIPMENT"),
    SHIPPED("SHIPPED"),
    RENTING("RENTING"),
    RETURN_REQUESTED("RETURN_REQUESTED"),
    COMPLETED("COMPLETED"),
    CANCELLED("CANCELLED");

    @EnumValue
    private final String code;

    OrderStatus(String code) { this.code = code; }

    @JsonValue
    public String getCode() { return code; }
}
