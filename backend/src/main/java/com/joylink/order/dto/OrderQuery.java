package com.joylink.order.dto;

import com.joylink.order.enums.OrderStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class OrderQuery {
    private OrderStatus status;
    private Boolean overdue;
    @Min(value = 1, message = "页码至少为 1")
    @Max(value = 9_007_199_254_740_991L, message = "页码超出允许范围")
    @Schema(defaultValue = "1")
    private long page = 1;
    @Min(value = 1, message = "每页至少一条") @Max(value = 100, message = "每页最多一百条")
    @Schema(defaultValue = "20")
    private long pageSize = 20;
}
