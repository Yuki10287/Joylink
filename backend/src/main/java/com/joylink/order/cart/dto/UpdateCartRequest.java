package com.joylink.order.cart.dto;

import jakarta.validation.constraints.NotNull;

/**
 * 租赁车租期请求，只接受数据库约束中的三个租期。
 *
 * AI 辅助：请求结构经 Codex 协助整理，3/7/14 天约束由服务层和数据库共同保证。
 */
public record UpdateCartRequest(@NotNull Integer rentalDays) {
}
