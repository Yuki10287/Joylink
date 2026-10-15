package com.joylink.shared.audit;

import com.fasterxml.jackson.databind.JsonNode;
import com.joylink.shared.audit.enums.ActorKind;
import com.joylink.shared.audit.enums.EntityType;
import com.joylink.shared.audit.enums.OperationAction;
import com.joylink.shared.audit.enums.OperationResult;
import com.joylink.shared.audit.enums.OperationSource;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.time.LocalDateTime;

/** 业务方提供的记录内容；编号与实际记录时间由数据库生成。 */
public record OperationLogEntry(
        @NotNull ActorKind actorKind,
        @Positive Long actorId,
        @NotNull OperationSource source,
        @NotNull OperationAction action,
        @NotNull EntityType entityType,
        @Positive Long entityId,
        @NotNull OperationResult result,
        JsonNode detail,
        @NotNull LocalDateTime occurredAt) {
}
