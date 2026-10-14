package com.joylink.shared.audit.model;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.fasterxml.jackson.annotation.JsonValue;

/** Stable API/database codes; never persist ordinal values. */
public enum LogType {
    USER_BEHAVIOR("USER_BEHAVIOR"),
    ADMIN_OPERATION("ADMIN_OPERATION"),
    SYSTEM("SYSTEM");

    @EnumValue
    private final String code;

    LogType(String code) { this.code = code; }

    @JsonValue
    public String getCode() { return code; }
}
