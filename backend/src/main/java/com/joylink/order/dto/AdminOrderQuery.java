package com.joylink.order.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Positive;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class AdminOrderQuery extends OrderQuery {
    @Positive
    @Schema(type = "string", pattern = "^[0-9]+$", description = "只查询该顾客的订单；仅管理员接口接受此条件")
    private Long customerId;
}
