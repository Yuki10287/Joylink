package com.joylink.order.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import com.joylink.order.entity.OrderItem;
import com.joylink.shared.web.json.MoneySerializer;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;

@Schema(requiredProperties = {"gameId", "gameName", "dailyRent", "deposit"})
public record OrderItemView(
        @Schema(type = "string", pattern = "^[0-9]+$")
        @JsonSerialize(using = ToStringSerializer.class) Long gameId,
        String gameName,
        @Schema(type = "string", example = "36.00")
        @JsonSerialize(using = MoneySerializer.class) BigDecimal dailyRent,
        @Schema(type = "string", example = "36.00")
        @JsonSerialize(using = MoneySerializer.class) BigDecimal deposit) {
    public static OrderItemView from(OrderItem item) {
        return new OrderItemView(item.getGameId(), item.getGameNameSnapshot(),
                item.getDailyRentSnapshot(), item.getDepositSnapshot());
    }
}
