package com.joylink.operations;

import com.joylink.order.dto.OrderStatistics;
import com.joylink.order.service.OrderStatisticsService;
import com.joylink.shared.audit.OperationLogQuery;
import com.joylink.shared.audit.OperationLogService;
import com.joylink.shared.audit.OperationLogScope;
import com.joylink.shared.audit.enums.OperationAction;
import java.util.Set;
import com.joylink.shared.audit.OperationLogView;
import com.joylink.shared.web.RequestIdFilter;
import com.joylink.shared.web.response.ApiResponse;
import com.joylink.shared.web.response.PageResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "运营查询", description = "仅管理员（ADMIN）可访问；具体操作范围见接口说明。")
@SecurityRequirement(name = "sessionCookie")
@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", ref = "#/components/responses/Error403")
@RestController
@RequestMapping(value = "/admin", produces = MediaType.APPLICATION_JSON_VALUE)
@RequiredArgsConstructor
public class AdminOperationsController {
    private final OrderStatisticsService statistics;
    private final OperationLogService logs;

    @Operation(operationId = "getOrderStatistics", summary = "查看全部历史订单的三项统计", description = "仅管理员。")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "请求成功", useReturnTypeSchema = true)
    @GetMapping("/statistics")
    public ApiResponse<OrderStatistics> statistics(HttpServletRequest request) {
        return ApiResponse.ok(statistics.getStatistics(), RequestIdFilter.requestId(request));
    }

    @Operation(operationId = "listOperationLogs", summary = "分页查看关键操作记录", description = "仅管理员，按记录编号倒序；默认排除浏览，显式选择 GAME_VIEWED 时可查询浏览记录。")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "请求成功", useReturnTypeSchema = true)
    @GetMapping("/operation-logs")
    public ApiResponse<PageResult<OperationLogView>> logs(@ParameterObject @Valid @ModelAttribute OperationLogQuery query,
            HttpServletRequest request) {
        var scope = new OperationLogScope(null, null, null, null,
                query.getAction() == null ? Set.of(OperationAction.GAME_VIEWED) : Set.of(), false);
        return ApiResponse.ok(logs.list(query, scope), RequestIdFilter.requestId(request));
    }
}
