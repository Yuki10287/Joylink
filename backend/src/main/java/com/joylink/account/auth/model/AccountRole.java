package com.joylink.account.auth.model;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.fasterxml.jackson.annotation.JsonValue;

/** Stable API/database codes; never persist ordinal values. */
public enum AccountRole {
    CUSTOMER("CUSTOMER"),
    ADMIN("ADMIN");

    @EnumValue
    private final String code;

    AccountRole(String code) { this.code = code; }

    @JsonValue
    public String getCode() { return code; }
}
