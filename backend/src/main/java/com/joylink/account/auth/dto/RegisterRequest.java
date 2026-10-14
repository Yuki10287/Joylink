package com.joylink.account.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 顾客注册请求；不包含 role/status 等服务端决定的字段。
 *
 * AI 辅助：校验边界经 Codex 协助整理，并由项目使用者确认注册只创建 CUSTOMER。
 */
public record RegisterRequest(
        @NotBlank @Email @Size(max = 254) String email,
        @NotBlank @Size(max = 50) String nickname,
        // 密码的 8–72 边界按 UTF-8 字节计算，由 AuthService 统一校验。
        @NotBlank String password) {
}
