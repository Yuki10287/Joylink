package com.joylink.account.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import com.joylink.account.AccountRole;
import com.joylink.account.entity.Account;
import com.joylink.shared.web.json.UtcDateTimeSerializer;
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
        @Schema(type = "string", format = "date-time")
        @JsonSerialize(using = UtcDateTimeSerializer.class) LocalDateTime createdAt) {
    public static AccountProfile from(Account account) {
        return new AccountProfile(account.getId(), account.getUsername(), account.getNickname(),
                account.getEmail(), account.getRole(), account.getCreatedAt());
    }
}
