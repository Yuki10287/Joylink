package com.joylink.operations;

import com.joylink.shared.web.response.PageResult;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

public interface CustomerVisitService {
    void record(long customerId, long authVersion, long gameId);
    PageResult<GameVisitView> list(long customerId, @NotNull @Valid GameVisitQuery query);
}
