package com.joylink.shared.audit;

import com.joylink.shared.audit.enums.EntityType;
import com.joylink.shared.audit.enums.OperationAction;
import com.joylink.shared.audit.enums.OperationResult;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class OperationLogQuery {
    private OperationAction action;
    private EntityType entityType;
    @Schema(type = "string", pattern = "^[1-9][0-9]*$")
    @Positive private Long entityId;
    private OperationResult result;
    @Min(value = 1, message = "页码至少为 1")
    @Max(value = 9_007_199_254_740_991L, message = "页码超出允许范围")
    @Schema(defaultValue = "1")
    private long page = 1;
    @Min(value = 1, message = "每页至少一条") @Max(value = 100, message = "每页最多一百条")
    @Schema(defaultValue = "20")
    private long pageSize = 20;
}
