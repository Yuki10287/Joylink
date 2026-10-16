package com.joylink.catalog.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import com.joylink.catalog.entity.Category;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(requiredProperties = {"id", "name", "enabled"})
public record CategoryView(@Schema(type = "string", pattern = "^[0-9]+$")
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        String name, boolean enabled) {
    public static CategoryView from(Category category) {
        return new CategoryView(category.getId(), category.getName(), category.getEnabled());
    }
}
