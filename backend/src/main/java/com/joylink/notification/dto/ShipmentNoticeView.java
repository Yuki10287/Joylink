package com.joylink.notification.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;

@Schema(requiredProperties = {"orderId", "recipientEmail", "createdAt", "latestAttempt"})
public record ShipmentNoticeView(
        @Schema(type = "string", pattern = "^[0-9]+$")
        @JsonSerialize(using = ToStringSerializer.class) long orderId,
        String recipientEmail,
        @Schema(type = "string", format = "local-date-time", description = "北京时间，无时区后缀", example = "2026-10-17T20:30:00")
        LocalDateTime createdAt,
        MailAttemptView latestAttempt) {}
