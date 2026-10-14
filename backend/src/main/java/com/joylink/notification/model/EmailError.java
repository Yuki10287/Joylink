package com.joylink.notification.model;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.fasterxml.jackson.annotation.JsonValue;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** Stable API/database codes; never persist ordinal values. */
@Getter
@RequiredArgsConstructor
public enum EmailError {
    SMTP_SEND_FAILED("SMTP_SEND_FAILED");

    @EnumValue
    @JsonValue
    private final String code;
}
