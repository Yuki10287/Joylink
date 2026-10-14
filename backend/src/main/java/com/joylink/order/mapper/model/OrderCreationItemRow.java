package com.joylink.order.mapper.model;

import com.joylink.catalog.model.ShelfStatus;
import java.math.BigDecimal;
import lombok.Getter;
import lombok.Setter;

/** 下单时从租赁车重查的游戏当前状态与价格。 */
@Getter
@Setter
public class OrderCreationItemRow {

    private Long itemId;
    private Long gameId;
    private String gameName;
    private BigDecimal dailyRent;
    private BigDecimal deposit;
    private ShelfStatus shelfStatus;
    private java.time.LocalDateTime deletedAt;
    private Boolean categoryEnabled;
}
