package com.joylink.order.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(requiredProperties = {"gameId", "gameName", "rentalCount"})
public record GameRentalCount(
        @Schema(type = "string", pattern = "^[0-9]+$")
        @JsonSerialize(using = ToStringSerializer.class) Long gameId,
        @Schema(description = "计入统计的订单中，最新订单编号对应的游戏名称快照") String gameName,
        long rentalCount) {
}
