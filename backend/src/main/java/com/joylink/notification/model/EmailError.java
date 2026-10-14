package com.joylink.notification.model;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.fasterxml.jackson.annotation.JsonValue;

/** Stable API/database codes; never persist ordinal values. */
public enum EmailError {
    SMTP_SEND_FAILED("SMTP_SEND_FAILED");

    @EnumValue
    private final String code;

    EmailError(String code) { this.code = code; }

    @JsonValue
    public String getCode() { return code; }
}
