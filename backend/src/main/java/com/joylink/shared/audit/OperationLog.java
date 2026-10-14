package com.joylink.shared.audit;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler;
import com.fasterxml.jackson.databind.JsonNode;
import com.joylink.shared.audit.enums.ActorKind;
import com.joylink.shared.audit.enums.EntityType;
import com.joylink.shared.audit.enums.OperationAction;
import com.joylink.shared.audit.enums.OperationResult;
import com.joylink.shared.audit.enums.OperationSource;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

/** operation_log 表映射；DATETIME 字段按 UTC 解释，业务规则由所属模块服务校验。 */
@Getter
@Setter
@TableName(value = "operation_log", autoResultMap = true)
public class OperationLog {
    @TableId(type = IdType.AUTO)
    private Long id;

    private ActorKind actorKind;

    private Long actorId;

    private OperationSource source;

    private OperationAction action;

    private EntityType entityType;

    private Long entityId;

    private OperationResult result;

    @TableField(typeHandler = JacksonTypeHandler.class)
    private JsonNode detail;

    private LocalDateTime occurredAt;

    private LocalDateTime recordedAt;
}
