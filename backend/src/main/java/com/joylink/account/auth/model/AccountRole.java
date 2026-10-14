package com.joylink.account.auth.model;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.fasterxml.jackson.annotation.JsonValue;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** Stable API/database codes; never persist ordinal values. */
@Getter
@RequiredArgsConstructor
public enum AccountRole {
    CUSTOMER("CUSTOMER"),
    ADMIN("ADMIN");

    @EnumValue
    @JsonValue
    private final String code;
}
