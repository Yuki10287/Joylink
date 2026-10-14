package com.joylink.account.auth.dto;

/**
 * 认证接口的稳定错误码。
 *
 * AI 辅助：错误响应形状经 Codex 协助整理，消息和状态码由项目使用者复核。
 */
public record AuthError(String code, String message) {
}
