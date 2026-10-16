package com.joylink.notification.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import com.joylink.shared.web.json.UtcDateTimeSerializer;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;

@Schema(requiredProperties = {"orderId", "recipientEmail", "createdAt", "latestAttempt"})
public record ShipmentNoticeView(
        @Schema(type = "string", pattern = "^[0-9]+$")
        @JsonSerialize(using = ToStringSerializer.class) long orderId,
        String recipientEmail,
        @Schema(type = "string", format = "date-time")
        @JsonSerialize(using = UtcDateTimeSerializer.class) LocalDateTime createdAt,
        MailAttemptView latestAttempt) {}
