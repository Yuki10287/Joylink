package com.joylink.order.cart.dto;

import jakarta.validation.constraints.NotNull;

/**
 * 加入租赁车请求。
 *
 * AI 辅助：请求字段边界经 Codex 协助整理，游戏状态由服务端重新查询。
 */
public record AddCartItemRequest(@NotNull Long gameId) {
}
