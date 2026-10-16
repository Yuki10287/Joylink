package com.joylink.order.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;

@Schema(requiredProperties = {"confirmationKey", "content", "orderId"})
public record ConfirmationView(UUID confirmationKey, CheckoutRequest content,
        @Schema(nullable = true, type = "string", pattern = "^[0-9]+$")
        @JsonSerialize(using = ToStringSerializer.class) Long orderId) {
}
