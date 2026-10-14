package com.joylink.order.model;

import java.math.BigDecimal;
import lombok.Getter;
import lombok.Setter;

/** rental_order_item 写入模型及查询投影。 */
@Getter
@Setter
public class OrderItemSnapshot {

    private Long id;
    private Long orderId;
    private Long gameId;
    private String gameName;
    private BigDecimal dailyRent;
    private BigDecimal deposit;
    private BigDecimal rentSubtotal;
}
