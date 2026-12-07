package com.joylink.account.controller;

import com.joylink.account.dto.AccountProfile;
import com.joylink.account.dto.CustomerQuery;
import com.joylink.account.dto.UpdateProfileRequest;
import com.joylink.account.security.AccountPrincipal;
import com.joylink.account.service.CustomerService;
import com.joylink.shared.audit.GameVisitQuery;
import com.joylink.shared.audit.GameVisitView;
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

@Tag(name = "客户管理", description = "仅管理员可查看顾客资料、租赁与浏览记录；不返回密码或会话信息。")
@SecurityRequirement(name = "sessionCookie")
@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", ref = "#/components/responses/Error403")
@RestController
@RequestMapping(value = "/admin/customers", produces = MediaType.APPLICATION_JSON_VALUE)
@RequiredArgsConstructor
public class AdminCustomerController {
    private final CustomerService customers;

    @Operation(operationId = "listAdminCustomers", summary = "搜索并分页查询顾客", description = "按昵称、用户名或邮箱包含匹配；注册较新的顾客在前，排除管理员账户。")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "请求成功", useReturnTypeSchema = true)
    @GetMapping
    public ApiResponse<PageResult<AccountProfile>> list(@ParameterObject @Valid @ModelAttribute CustomerQuery query,
            HttpServletRequest request) {
        return ApiResponse.ok(customers.list(query), RequestIdFilter.requestId(request));
    }

    @Operation(operationId = "getAdminCustomer", summary = "查看顾客资料")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "请求成功", useReturnTypeSchema = true)
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", ref = "#/components/responses/Error404")
    @GetMapping("/{customerId}")
    public ApiResponse<AccountProfile> get(
            @Parameter(schema = @Schema(type = "string", pattern = "^[0-9]+$")) @PathVariable long customerId,
            HttpServletRequest request) {
        return ApiResponse.ok(customers.get(customerId), RequestIdFilter.requestId(request));
    }

    @Operation(operationId = "updateAdminCustomer", summary = "修改顾客昵称和邮箱",
            description = "仅维护这两个字段；用户名、密码和角色不可修改。不会改写历史订单或已固定的发货邮件。成功修改与操作日志在同一事务提交。")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "请求成功", useReturnTypeSchema = true)
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", ref = "#/components/responses/Error404")
    @PutMapping("/{customerId}/profile")
    public ApiResponse<AccountProfile> update(@AuthenticationPrincipal AccountPrincipal principal,
            @Parameter(schema = @Schema(type = "string", pattern = "^[0-9]+$")) @PathVariable long customerId,
            @Valid @RequestBody UpdateProfileRequest input, HttpServletRequest request) {
        return ApiResponse.ok(customers.update(principal.getAccountId(), principal.getAuthVersion(), customerId, input),
                RequestIdFilter.requestId(request));
    }

    @Operation(operationId = "listCustomerGameVisits", summary = "查看顾客浏览记录",
            description = "仅记录上线后已登录顾客主动打开的公开游戏详情；按北京时间筛选，结束日期包含当天，最新访问在前。")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "请求成功", useReturnTypeSchema = true)
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", ref = "#/components/responses/Error404")
    @GetMapping("/{customerId}/visits")
    public ApiResponse<PageResult<GameVisitView>> visits(
            @Parameter(schema = @Schema(type = "string", pattern = "^[0-9]+$")) @PathVariable long customerId,
            @ParameterObject @Valid @ModelAttribute GameVisitQuery query, HttpServletRequest request) {
        return ApiResponse.ok(customers.visits(customerId, query), RequestIdFilter.requestId(request));
    }
}
