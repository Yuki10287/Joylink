package com.joylink.catalog.model;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.fasterxml.jackson.annotation.JsonValue;

/** Stable API/database codes; never persist ordinal values. */
public enum ShelfStatus {
    ON_SHELF("ON_SHELF"),
    OFF_SHELF("OFF_SHELF");

    @EnumValue
    private final String code;

    ShelfStatus(String code) { this.code = code; }

    @JsonValue
    public String getCode() { return code; }
}
