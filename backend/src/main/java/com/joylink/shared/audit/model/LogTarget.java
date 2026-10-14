package com.joylink.shared.audit.model;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.fasterxml.jackson.annotation.JsonValue;

/** Stable API/database codes; never persist ordinal values. */
public enum LogTarget {
    RENTAL_ORDER("RENTAL_ORDER");

    @EnumValue
    private final String code;

    LogTarget(String code) { this.code = code; }

    @JsonValue
    public String getCode() { return code; }
}
