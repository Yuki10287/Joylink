package com.joylink.order.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

public record CreateOrderRequest(@NotNull(message = "确认标识不能为空") UUID confirmationKey,
        @NotNull(message = "确认内容不能为空") @Valid CheckoutRequest content) {
}
