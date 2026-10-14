package com.joylink.catalog.model;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.fasterxml.jackson.annotation.JsonValue;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** Stable API/database codes; never persist ordinal values. */
@Getter
@RequiredArgsConstructor
public enum ShelfStatus {
    ON_SHELF("ON_SHELF"),
    OFF_SHELF("OFF_SHELF");

    @EnumValue
    @JsonValue
    private final String code;
}
