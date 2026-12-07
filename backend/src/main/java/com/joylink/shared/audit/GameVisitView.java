package com.joylink.shared.audit;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;

@Schema(requiredProperties = {"id", "gameId", "gameName", "coverUrl", "occurredAt"})
public record GameVisitView(
        @Schema(type = "string", pattern = "^[0-9]+$")
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        @Schema(type = "string", pattern = "^[0-9]+$")
        @JsonSerialize(using = ToStringSerializer.class) Long gameId,
        String gameName, String coverUrl,
        @Schema(type = "string", format = "local-date-time", description = "北京时间，无时区后缀")
        LocalDateTime occurredAt) {
    public static GameVisitView from(OperationLog log) {
        return new GameVisitView(log.getId(), log.getEntityId(), log.getDetail().get("gameName").asText(),
                log.getDetail().get("coverUrl").asText(), log.getOccurredAt());
    }
}
