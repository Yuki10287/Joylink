package com.joylink.account.auth.model;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.fasterxml.jackson.annotation.JsonValue;

/** Stable API/database codes; never persist ordinal values. */
public enum AccountStatus {
    ACTIVE("ACTIVE"),
    DISABLED("DISABLED");

    @EnumValue
    private final String code;

    AccountStatus(String code) { this.code = code; }

    @JsonValue
    public String getCode() { return code; }
}
