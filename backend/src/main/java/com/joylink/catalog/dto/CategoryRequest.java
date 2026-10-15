package com.joylink.catalog.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record CategoryRequest(
        @NotBlank(message = "分类名称不能为空") String name,
        @NotNull(message = "请选择分类是否启用") Boolean enabled) {
}
