package com.joylink.notification.model;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.fasterxml.jackson.annotation.JsonValue;

/** Stable API/database codes; never persist ordinal values. */
public enum EmailStatus {
    PENDING("PENDING"),
    SENT("SENT"),
    FAILED("FAILED");

    @EnumValue
    private final String code;

    EmailStatus(String code) { this.code = code; }

    @JsonValue
    public String getCode() { return code; }
}
