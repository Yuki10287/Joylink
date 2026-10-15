package com.joylink.order.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record RentalDaysRequest(@NotNull(message = "请选择租期")
        @Min(value = 3, message = "租期至少为 3 天") @Max(value = 30, message = "租期最多为 30 天") Integer rentalDays) {
}
