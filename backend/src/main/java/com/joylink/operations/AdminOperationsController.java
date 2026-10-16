package com.joylink.operations;

import com.joylink.order.dto.OrderStatistics;
import com.joylink.order.service.OrderStatisticsService;
import com.joylink.shared.audit.OperationLogQuery;
import com.joylink.shared.audit.OperationLogService;
import com.joylink.shared.audit.OperationLogView;
import com.joylink.shared.web.RequestIdFilter;
import com.joylink.shared.web.response.ApiResponse;
import com.joylink.shared.web.response.PageResult;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
public class AdminOperationsController {
    private final OrderStatisticsService statistics;
    private final OperationLogService logs;

    @Operation(summary = "管理员查看全部历史订单的三项统计")
    @GetMapping("/statistics")
    public ApiResponse<OrderStatistics> statistics(HttpServletRequest request) {
        return ApiResponse.ok(statistics.getStatistics(), RequestIdFilter.requestId(request));
    }

    @Operation(summary = "管理员分页查看关键操作记录，按记录编号倒序")
    @GetMapping("/operation-logs")
    public ApiResponse<PageResult<OperationLogView>> logs(@Valid @ModelAttribute OperationLogQuery query,
            HttpServletRequest request) {
        return ApiResponse.ok(logs.list(query), RequestIdFilter.requestId(request));
    }
}
