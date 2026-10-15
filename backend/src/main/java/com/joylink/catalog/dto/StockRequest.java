package com.joylink.catalog.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record StockRequest(
        @NotNull(message = "请填写总库存")
        @Min(value = 0, message = "总库存不能为负数") Integer totalStock) {
}
