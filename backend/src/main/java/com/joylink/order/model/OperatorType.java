package com.joylink.order.model;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.fasterxml.jackson.annotation.JsonValue;

/** Stable API/database codes; never persist ordinal values. */
public enum OperatorType {
    CUSTOMER("CUSTOMER"),
    ADMIN("ADMIN"),
    SYSTEM("SYSTEM");

    @EnumValue
    private final String code;

    OperatorType(String code) { this.code = code; }

    @JsonValue
    public String getCode() { return code; }
}
