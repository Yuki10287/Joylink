package com.joylink.account.auth.dto;

import com.joylink.account.auth.model.AccountRole;

/**
 * 可公开返回的当前用户信息。
 *
 * AI 辅助：响应字段经 Codex 协助整理，并由项目使用者确认绝不包含密码哈希。
 */
public record AuthUserResponse(Long id, String email, String nickname, AccountRole role) {
}
