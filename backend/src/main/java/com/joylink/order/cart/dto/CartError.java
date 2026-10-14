package com.joylink.order.cart.dto;

/**
 * 租赁车接口的稳定错误结构。
 *
 * AI 辅助：错误码结构经 Codex 协助整理，并与认证接口的返回风格保持一致。
 */
public record CartError(String code, String message) {
}
