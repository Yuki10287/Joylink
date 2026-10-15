package com.joylink.order.entity;

import java.math.BigDecimal;
import lombok.Getter;
import lombok.Setter;

/** order_item 表映射，联合主键为 order_id、game_id；保存下单时的游戏快照。 */
@Getter
@Setter
public class OrderItem {
    private Long orderId;

    private Long gameId;

    private String gameNameSnapshot;

    private BigDecimal dailyRentSnapshot;

    private BigDecimal depositSnapshot;
}
