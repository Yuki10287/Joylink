package com.joylink.order.model;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.fasterxml.jackson.annotation.JsonValue;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** Stable API/database codes; never persist ordinal values. */
@Getter
@RequiredArgsConstructor
public enum OperatorType {
    CUSTOMER("CUSTOMER"),
    ADMIN("ADMIN"),
    SYSTEM("SYSTEM");

    @EnumValue
    @JsonValue
    private final String code;
}
