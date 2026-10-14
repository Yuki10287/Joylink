package com.joylink.order.cart.mapper.model;

import java.math.BigDecimal;
import lombok.Getter;
import lombok.Setter;

/**
 * 租赁车及其条目的联表行。
 *
 * AI 辅助：联表投影经 Codex 协助整理，并按目录与租赁车表字段复核。
 */
@Getter
@Setter
public class RentalCartRow {

    private Long cartId;
    private Long userId;
    private Integer rentalDays;
    private Long itemId;
    private Long gameId;
    private String gameName;
    private String coverUrl;
    private BigDecimal dailyRent;
    private BigDecimal deposit;
    private Integer totalQuantity;
    private Integer availableQuantity;
}
