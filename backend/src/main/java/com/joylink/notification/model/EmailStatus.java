package com.joylink.notification.model;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.fasterxml.jackson.annotation.JsonValue;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** Stable API/database codes; never persist ordinal values. */
@Getter
@RequiredArgsConstructor
public enum EmailStatus {
    PENDING("PENDING"),
    SENT("SENT"),
    FAILED("FAILED");

    @EnumValue
    @JsonValue
    private final String code;
}
