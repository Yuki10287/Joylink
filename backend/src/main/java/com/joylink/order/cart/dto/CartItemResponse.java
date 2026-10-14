package com.joylink.order.cart.dto;

import java.math.BigDecimal;

/**
 * 租赁车条目响应。
 *
 * AI 辅助：响应字段经 Codex 协助整理，金额采用数据库中的日租和押金快照来源。
 */
public record CartItemResponse(
        Long id,
        Long gameId,
        String name,
        String coverUrl,
        BigDecimal dailyRent,
        BigDecimal deposit,
        Integer totalQuantity,
        Integer availableQuantity) {
}
