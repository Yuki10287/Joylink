package com.joylink.catalog.model;

import lombok.Getter;
import lombok.Setter;

/** 支付时按游戏 ID 排序加锁的库存行。 */
@Getter
@Setter
public class InventoryStock {

    private Long gameId;
    private Integer availableQuantity;
    private Integer version;
}
