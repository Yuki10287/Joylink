package com.joylink.order.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.joylink.shared.web.json.MoneySerializer;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.List;

@Schema(requiredProperties = {"orderCount", "simulatedRentIncome", "games"})
public record OrderStatistics(
        long orderCount,
        @Schema(description = "模拟租金收入：已支付且未取消订单的原租金之和", type = "string", example = "36.00")
        @JsonSerialize(using = MoneySerializer.class) BigDecimal simulatedRentIncome,
        @Schema(description = "有有效租赁记录的游戏，按游戏编号升序；未出现的游戏租赁次数为 0")
        List<GameRentalCount> games) {
}
