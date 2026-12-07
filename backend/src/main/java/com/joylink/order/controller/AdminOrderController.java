package com.joylink.order.controller;

import com.joylink.account.security.AccountPrincipal;
import com.joylink.order.dto.AdminOrderQuery;
import com.joylink.order.dto.OrderListItem;
import com.joylink.order.dto.OrderView;
import com.joylink.order.dto.ReturnCompletionRequest;
import com.joylink.order.dto.TrackingRequest;
import com.joylink.order.service.OrderService;
import com.joylink.shared.web.RequestIdFilter;
import com.joylink.shared.web.response.ApiResponse;
import com.joylink.shared.web.response.ErrorResponse;
import com.joylink.shared.web.response.PageResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;


@Tag(name = "订单管理", description = "仅管理员（ADMIN）可访问；具体操作范围见接口说明。")
@SecurityRequirement(name = "sessionCookie")
@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", ref = "#/components/responses/Error403")
@RestController
@RequestMapping(value = "/admin/orders", produces = MediaType.APPLICATION_JSON_VALUE)
@RequiredArgsConstructor
public class AdminOrderController {
    private final OrderService orders;

    @Operation(operationId = "listAdminOrders", summary = "分页查询全部订单", description = "仅管理员；附订单卡带名称快照及当前封面，下架卡带仍可识别。")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "请求成功", useReturnTypeSchema = true)
    @GetMapping
    public ApiResponse<PageResult<OrderListItem>> list(@ParameterObject @Valid @ModelAttribute AdminOrderQuery query,
            HttpServletRequest request) {
        return ApiResponse.ok(orders.listForAdmin(query), RequestIdFilter.requestId(request));
    }

    @Operation(operationId = "getAdminOrder", summary = "查看订单详情", description = "仅管理员。")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "请求成功", useReturnTypeSchema = true)
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", ref = "#/components/responses/Error404")
    @GetMapping("/{orderId}")
    public ApiResponse<OrderView> get(@Parameter(schema = @Schema(implementation = String.class, pattern = "^[0-9]+$")) @PathVariable long orderId, HttpServletRequest request) {
        return ApiResponse.ok(orders.getForAdmin(orderId), RequestIdFilter.requestId(request));
    }

    @Operation(operationId = "shipOrder", summary = "登记发货并提交一次邮件通知",
            description = "仅管理员，状态或重复发货内容冲突返回 ORDER_STATE_CONFLICT。"
                    + "503 可能发生在发货事务成功提交之后；收到后先查询订单状态及发货单号，再核实发货通知，"
                    + "不能直接判定发货失败或自动重放发货请求。")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "请求成功", useReturnTypeSchema = true)
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", ref = "#/components/responses/Error404")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", ref = "#/components/responses/Error409")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "503",
            description = "服务暂不可用，不代表发货一定失败。邮件 API 未配置时，发货事务已提交且不会回滚。"
                    + "调用方须先 GET /api/admin/orders/{orderId} 核实订单状态及发货单号；"
                    + "若已发货，再 GET /api/admin/orders/{orderId}/shipment-notice 核实通知，"
                    + "不能直接判定发货失败或自动重放发货请求。",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = ErrorResponse.class)))
    @PostMapping("/{orderId}/shipment")
    public ApiResponse<OrderView> ship(@AuthenticationPrincipal AccountPrincipal principal,
            @Parameter(schema = @Schema(implementation = String.class, pattern = "^[0-9]+$")) @PathVariable long orderId, @Valid @RequestBody TrackingRequest input, HttpServletRequest request) {
        return ApiResponse.ok(orders.ship(principal.getAccountId(), principal.getAuthVersion(), orderId, input),
                RequestIdFilter.requestId(request));
    }

    @Operation(operationId = "completeOrderReturn", summary = "确认整单归还", description = "仅管理员，状态不允许时返回 ORDER_STATE_CONFLICT；无需请求体，提供时只接受空对象。")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "请求成功", useReturnTypeSchema = true)
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", ref = "#/components/responses/Error404")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", ref = "#/components/responses/Error409")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "503", ref = "#/components/responses/Error503")
    @PostMapping("/{orderId}/return-completion")
    public ApiResponse<OrderView> completeReturn(@AuthenticationPrincipal AccountPrincipal principal,
            @Parameter(schema = @Schema(implementation = String.class, pattern = "^[0-9]+$")) @PathVariable long orderId, @RequestBody(required = false) ReturnCompletionRequest input,
            HttpServletRequest request) {
        return ApiResponse.ok(orders.completeReturn(principal.getAccountId(), principal.getAuthVersion(), orderId),
                RequestIdFilter.requestId(request));
    }
}
