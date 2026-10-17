package com.joylink.account.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import com.joylink.account.AccountRole;
import com.joylink.account.entity.Account;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;

@Schema(requiredProperties = {"id", "username", "nickname", "email", "role", "createdAt"})
public record AccountProfile(
        @Schema(type = "string", pattern = "^[0-9]+$")
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        String username,
        String nickname,
        String email,
        AccountRole role,
        @Schema(type = "string", format = "local-date-time", description = "北京时间，无时区后缀", example = "2026-10-17T20:30:00")
        LocalDateTime createdAt) {
    public static AccountProfile from(Account account) {
        return new AccountProfile(account.getId(), account.getUsername(), account.getNickname(),
                account.getEmail(), account.getRole(), account.getCreatedAt());
    }
}
