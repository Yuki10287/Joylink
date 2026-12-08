package com.joylink.shared.audit;

import com.joylink.shared.audit.enums.ActorKind;
import com.joylink.shared.audit.enums.OperationAction;
import java.time.LocalDateTime;
import java.util.Set;

/** 由业务调用方确定查询范围；时间区间为左闭右开。 */
public record OperationLogScope(ActorKind actorKind, Long actorId, LocalDateTime from,
        LocalDateTime before, Set<OperationAction> excludedActions, boolean chronological) {
    public static final OperationLogScope ALL = new OperationLogScope(null, null, null, null, Set.of(), false);
    public OperationLogScope { excludedActions = Set.copyOf(excludedActions); }
}
