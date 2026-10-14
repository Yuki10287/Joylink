package com.joylink.shared.audit.model;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.fasterxml.jackson.annotation.JsonValue;

/** Stable API/database codes; never persist ordinal values. */
public enum LogAction {
    SHIP_ORDER("SHIP_ORDER");

    @EnumValue
    private final String code;

    LogAction(String code) { this.code = code; }

    @JsonValue
    public String getCode() { return code; }
}
