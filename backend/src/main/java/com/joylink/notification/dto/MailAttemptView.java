package com.joylink.notification.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import com.joylink.notification.entity.MailAttempt;
import com.joylink.notification.enums.MailAttemptState;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;

@Schema(requiredProperties = {"id", "platformMessageId", "state", "createdAt", "updatedAt", "failureReason"})
public record MailAttemptView(
        @Schema(type = "string", pattern = "^[0-9]+$")
        @JsonSerialize(using = ToStringSerializer.class) long id,
        @Schema(types = {"string", "null"}) String platformMessageId,
        MailAttemptState state,
        @Schema(type = "string", format = "local-date-time", description = "北京时间，无时区后缀", example = "2026-10-17T20:30:00")
        LocalDateTime createdAt,
        @Schema(type = "string", format = "local-date-time", description = "北京时间，无时区后缀", example = "2026-10-17T20:30:00")
        LocalDateTime updatedAt,
        @Schema(types = {"string", "null"}) String failureReason) {
    public static MailAttemptView from(MailAttempt attempt) {
        return new MailAttemptView(attempt.getId(), attempt.getPlatformMessageId(), attempt.getState(),
                attempt.getCreatedAt(), attempt.getUpdatedAt(), attempt.getFailureReason());
    }
}
