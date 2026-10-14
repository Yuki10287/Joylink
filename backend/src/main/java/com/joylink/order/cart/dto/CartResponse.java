package com.joylink.order.cart.dto;

import java.math.BigDecimal;
import java.util.List;

/**
 * 当前用户的租赁车及金额汇总。
 *
 * AI 辅助：金额字段和响应结构经 Codex 协助整理，租期、日租、押金计算由服务层复核。
 */
public record CartResponse(
        Integer rentalDays,
        List<CartItemResponse> items,
        BigDecimal rentAmount,
        BigDecimal depositAmount,
        BigDecimal payableAmount) {
}
