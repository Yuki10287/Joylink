package com.joylink.order.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import java.math.BigDecimal;
import lombok.Getter;
import lombok.Setter;

/** order_item 表映射；DATETIME 字段按 UTC 解释，业务规则由所属模块服务校验。 */
@Getter
@Setter
@TableName(value = "order_item", autoResultMap = true)
public class OrderItem {
    private Long orderId;

    private Long gameId;

    private String gameNameSnapshot;

    private BigDecimal dailyRentSnapshot;

    private BigDecimal depositSnapshot;
}
