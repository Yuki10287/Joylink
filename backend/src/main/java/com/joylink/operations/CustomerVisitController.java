package com.joylink.operations;

import com.joylink.account.security.AccountPrincipal;
import com.joylink.shared.web.RequestIdFilter;
import com.joylink.shared.web.response.ApiResponse;
import com.joylink.shared.web.response.PageResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@Tag(name = "客户浏览记录")
@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", ref = "#/components/responses/Error403")
@SecurityRequirement(name = "sessionCookie")
@RestController
@RequestMapping(produces = MediaType.APPLICATION_JSON_VALUE)
@RequiredArgsConstructor
public class CustomerVisitController {
    private final CustomerVisitService visits;

    @SecurityRequirement(name = "sessionCookie")
    @Operation(operationId = "recordGameVisit", summary = "记录本次游戏详情浏览",
            description = "仅顾客；身份、时间和游戏信息由服务端确定。仅主动打开详情时调用，不用于列表预加载；失败不会改变游戏或订单。")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "记录成功", useReturnTypeSchema = true)
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", ref = "#/components/responses/Error404")
    @PostMapping("/games/{id}/visits")
    public ApiResponse<Void> visit(@AuthenticationPrincipal AccountPrincipal principal,
            @Parameter(schema = @Schema(type = "string", pattern = "^[0-9]+$")) @PathVariable long id,
            HttpServletRequest request) {
        visits.record(principal.getAccountId(), principal.getAuthVersion(), id);
        return ApiResponse.ok(RequestIdFilter.requestId(request));
    }

    @Operation(operationId = "listCustomerGameVisits", summary = "查看顾客浏览记录",
            description = "仅记录上线后已登录顾客主动打开的公开游戏详情；按北京时间筛选，结束日期包含当天，最新访问在前。")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "请求成功", useReturnTypeSchema = true)
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", ref = "#/components/responses/Error404")
    @GetMapping("/admin/customers/{customerId}/visits")
    public ApiResponse<PageResult<GameVisitView>> visits(
            @Parameter(schema = @Schema(type = "string", pattern = "^[0-9]+$")) @PathVariable long customerId,
            @ParameterObject @Valid @ModelAttribute GameVisitQuery query, HttpServletRequest request) {
        return ApiResponse.ok(visits.list(customerId, query), RequestIdFilter.requestId(request));
    }
}
