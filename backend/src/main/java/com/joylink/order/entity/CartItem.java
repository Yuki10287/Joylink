package com.joylink.order.entity;

import lombok.Getter;
import lombok.Setter;

/** cart_item 表映射，联合主键为 customer_id、game_id。 */
@Getter
@Setter
public class CartItem {
    private Long customerId;

    private Long gameId;
}
