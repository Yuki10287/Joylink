package com.joylink.shared.audit;

import com.joylink.shared.web.response.PageResult;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

public interface OperationLogService {
    /** 在调用方业务事务内追加记录；写入失败交由事务回滚。 */
    void append(@NotNull @Valid OperationLogEntry entry);

    PageResult<OperationLogView> list(@NotNull @Valid OperationLogQuery query);
    PageResult<OperationLogView> list(@NotNull @Valid OperationLogQuery query, @NotNull OperationLogScope scope);

}
