package com.joylink.order.controller;

import com.joylink.account.security.AccountPrincipal;
import com.joylink.order.dto.CheckoutRequest;
import com.joylink.order.dto.ConfirmationView;
import com.joylink.order.dto.CreateOrderRequest;
import com.joylink.order.dto.OrderQuery;
import com.joylink.order.dto.OrderListItem;
import com.joylink.order.dto.OrderView;
import com.joylink.order.dto.TrackingRequest;
import com.joylink.order.enums.CancelReason;
import com.joylink.order.service.OrderService;
import com.joylink.shared.error.BusinessException;
import com.joylink.shared.error.ErrorCode;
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
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "顾客订单", description = "仅顾客（CUSTOMER）可访问；具体操作范围见接口说明。")
@SecurityRequirement(name = "sessionCookie")
@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", ref = "#/components/responses/Error403")
@RestController
@RequestMapping(produces = MediaType.APPLICATION_JSON_VALUE)
@RequiredArgsConstructor
public class OrderController {
    private final OrderService orders;

    @Operation(operationId = "saveCheckoutConfirmation", summary = "保存下单确认内容", description = "仅顾客，UUID 由客户端生成；同一标识内容不同返回 CONFIRMATION_CONTENT_MISMATCH。")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "请求成功", useReturnTypeSchema = true)
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", ref = "#/components/responses/Error409")
    @PutMapping("/checkout-confirmations/{key}")
    public ApiResponse<ConfirmationView> confirm(@AuthenticationPrincipal AccountPrincipal principal,
            @PathVariable UUID key, @Valid @RequestBody CheckoutRequest input, HttpServletRequest request) {
        return ApiResponse.ok(orders.confirm(principal.getAccountId(), principal.getAuthVersion(), key, input),
                RequestIdFilter.requestId(request));
    }

    @Operation(operationId = "getCheckoutConfirmation", summary = "读取本人下单确认内容", description = "仅顾客。")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "请求成功", useReturnTypeSchema = true)
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", ref = "#/components/responses/Error404")
    @GetMapping("/checkout-confirmations/{key}")
    public ApiResponse<ConfirmationView> getConfirmation(@AuthenticationPrincipal AccountPrincipal principal,
            @PathVariable UUID key, HttpServletRequest request) {
        return ApiResponse.ok(orders.getConfirmation(principal.getAccountId(), key), RequestIdFilter.requestId(request));
    }

    @Operation(operationId = "createOrder", summary = "创建租赁订单", description = "仅顾客，按确认标识幂等建单并占用库存；可能返回 CONFIRMATION_CONTENT_MISMATCH、GAME_NOT_RENTABLE、INSUFFICIENT_STOCK。")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "请求成功", useReturnTypeSchema = true)
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", ref = "#/components/responses/Error404")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", ref = "#/components/responses/Error409")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "503", ref = "#/components/responses/Error503")
    @PostMapping("/orders")
    public ApiResponse<OrderView> create(@AuthenticationPrincipal AccountPrincipal principal,
            @Valid @RequestBody CreateOrderRequest input, HttpServletRequest request) {
        return ApiResponse.ok(orders.create(principal.getAccountId(), principal.getAuthVersion(), input),
                RequestIdFilter.requestId(request));
    }

    @Operation(operationId = "listCustomerOrders", summary = "分页查询本人订单", description = "仅顾客，始终限定本人订单；games 按游戏编号排列，包含下单时名称及当前目录封面，下架卡带仍可在本人订单中识别。")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "请求成功", useReturnTypeSchema = true)
    @GetMapping("/orders")
    public ApiResponse<PageResult<OrderListItem>> list(@AuthenticationPrincipal AccountPrincipal principal,
            @ParameterObject @Valid @ModelAttribute OrderQuery query, HttpServletRequest request) {
        return ApiResponse.ok(orders.list(principal.getAccountId(), query), RequestIdFilter.requestId(request));
    }

    @Operation(operationId = "getCustomerOrder", summary = "查看本人订单", description = "仅顾客，不存在或不属于本人的订单返回 404。")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "请求成功", useReturnTypeSchema = true)
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", ref = "#/components/responses/Error404")
    @GetMapping("/orders/{orderId}")
    public ApiResponse<OrderView> get(@AuthenticationPrincipal AccountPrincipal principal,
            @Parameter(schema = @Schema(implementation = String.class, pattern = "^[0-9]+$")) @PathVariable long orderId, HttpServletRequest request) {
        return ApiResponse.ok(orders.get(principal.getAccountId(), orderId), RequestIdFilter.requestId(request));
    }

    @Operation(operationId = "payOrder", summary = "模拟支付订单", description = "仅顾客；状态不允许时返回 ORDER_STATE_CONFLICT，到期取消后返回 PAYMENT_DEADLINE_PASSED。")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "请求成功", useReturnTypeSchema = true)
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", ref = "#/components/responses/Error404")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", ref = "#/components/responses/Error409")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "503", ref = "#/components/responses/Error503")
    @PostMapping("/orders/{orderId}/payment")
    public ApiResponse<OrderView> pay(@AuthenticationPrincipal AccountPrincipal principal,
            @Parameter(schema = @Schema(implementation = String.class, pattern = "^[0-9]+$")) @PathVariable long orderId, HttpServletRequest request) {
        var result = orders.pay(principal.getAccountId(), principal.getAuthVersion(), orderId);
        // 服务已提交到期取消；此处抛错只转换 HTTP 响应，不回滚业务结果。
        if (result.order().paymentResult() == null && result.order().cancelReason() == CancelReason.PAYMENT_TIMEOUT) {
            throw new BusinessException(ErrorCode.PAYMENT_DEADLINE_PASSED);
        }
        return ApiResponse.ok(result, RequestIdFilter.requestId(request));
    }

    @Operation(operationId = "cancelOrder", summary = "取消订单", description = "仅顾客，状态不允许时返回 ORDER_STATE_CONFLICT；重复取消保留首次结果。")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "请求成功", useReturnTypeSchema = true)
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", ref = "#/components/responses/Error404")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", ref = "#/components/responses/Error409")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "503", ref = "#/components/responses/Error503")
    @PostMapping("/orders/{orderId}/cancellation")
    public ApiResponse<OrderView> cancel(@AuthenticationPrincipal AccountPrincipal principal,
            @Parameter(schema = @Schema(implementation = String.class, pattern = "^[0-9]+$")) @PathVariable long orderId, HttpServletRequest request) {
        return ApiResponse.ok(orders.cancel(principal.getAccountId(), principal.getAuthVersion(), orderId),
                RequestIdFilter.requestId(request));
    }

    @Operation(operationId = "confirmOrderReceipt", summary = "确认收货", description = "仅顾客，状态不允许时返回 ORDER_STATE_CONFLICT；重复操作保留首次结果。")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "请求成功", useReturnTypeSchema = true)
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", ref = "#/components/responses/Error404")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", ref = "#/components/responses/Error409")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "503", ref = "#/components/responses/Error503")
    @PostMapping("/orders/{orderId}/receipt")
    public ApiResponse<OrderView> receive(@AuthenticationPrincipal AccountPrincipal principal,
            @Parameter(schema = @Schema(implementation = String.class, pattern = "^[0-9]+$")) @PathVariable long orderId, HttpServletRequest request) {
        return ApiResponse.ok(orders.receive(principal.getAccountId(), principal.getAuthVersion(), orderId),
                RequestIdFilter.requestId(request));
    }

    @Operation(operationId = "submitOrderReturn", summary = "提交归还物流单号", description = "仅顾客，整单归还；状态或重复提交内容冲突时返回 ORDER_STATE_CONFLICT。")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "请求成功", useReturnTypeSchema = true)
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", ref = "#/components/responses/Error404")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", ref = "#/components/responses/Error409")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "503", ref = "#/components/responses/Error503")
    @PostMapping("/orders/{orderId}/return")
    public ApiResponse<OrderView> submitReturn(@AuthenticationPrincipal AccountPrincipal principal,
            @Parameter(schema = @Schema(implementation = String.class, pattern = "^[0-9]+$")) @PathVariable long orderId, @Valid @RequestBody TrackingRequest input, HttpServletRequest request) {
        return ApiResponse.ok(orders.submitReturn(principal.getAccountId(), principal.getAuthVersion(), orderId, input),
                RequestIdFilter.requestId(request));
    }
}
