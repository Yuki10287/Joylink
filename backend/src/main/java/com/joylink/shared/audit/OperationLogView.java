package com.joylink.shared.audit;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import com.joylink.shared.audit.enums.ActorKind;
import com.joylink.shared.audit.enums.EntityType;
import com.joylink.shared.audit.enums.OperationAction;
import com.joylink.shared.audit.enums.OperationResult;
import com.joylink.shared.audit.enums.OperationSource;
import com.joylink.shared.web.json.UtcDateTimeSerializer;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;
import java.util.Map;

@Schema(requiredProperties = {"id", "actorKind", "actorId", "source", "action", "entityType", "entityId",
        "result", "detail", "occurredAt", "recordedAt"})
public record OperationLogView(
        @Schema(type = "string", pattern = "^[0-9]+$")
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        ActorKind actorKind,
        @Schema(nullable = true, type = "string", pattern = "^[0-9]+$")
        @JsonSerialize(using = ToStringSerializer.class) Long actorId,
        OperationSource source,
        OperationAction action,
        EntityType entityType,
        @Schema(nullable = true, type = "string", pattern = "^[0-9]+$")
        @JsonSerialize(using = ToStringSerializer.class) Long entityId,
        OperationResult result,
        @Schema(implementation = Map.class, types = {"object", "null"}) JsonNode detail,
        @Schema(type = "string", format = "date-time")
        @JsonSerialize(using = UtcDateTimeSerializer.class) LocalDateTime occurredAt,
        @Schema(type = "string", format = "date-time")
        @JsonSerialize(using = UtcDateTimeSerializer.class) LocalDateTime recordedAt) {
    public static OperationLogView from(OperationLog log) {
        return new OperationLogView(log.getId(), log.getActorKind(), log.getActorId(), log.getSource(),
                log.getAction(), log.getEntityType(), log.getEntityId(), log.getResult(), log.getDetail(),
                log.getOccurredAt(), log.getRecordedAt());
    }
}
