package com.joylink.account.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 邮箱登录请求。
 *
 * AI 辅助：请求字段经 Codex 协助整理，密码不记录日志、不回显。
 */
public record LoginRequest(
        @NotBlank @Email @Size(max = 254) String email,
        // 密码的 8–72 边界按 UTF-8 字节计算，由 AuthService 统一校验。
        @NotBlank String password) {
}
