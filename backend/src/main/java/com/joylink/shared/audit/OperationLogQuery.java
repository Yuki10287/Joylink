package com.joylink.shared.audit;

import com.joylink.shared.audit.enums.EntityType;
import com.joylink.shared.audit.enums.OperationAction;
import com.joylink.shared.audit.enums.OperationResult;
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
    @Positive private Long entityId;
    private OperationResult result;
    @Min(value = 1, message = "页码至少为 1")
    @Max(value = 9_007_199_254_740_991L, message = "页码超出允许范围")
    private long page = 1;
    @Min(value = 1, message = "每页至少一条") @Max(value = 100, message = "每页最多一百条")
    private long pageSize = 20;
}
