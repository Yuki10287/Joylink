package com.joylink.order.controller;

import com.joylink.account.security.AccountPrincipal;
import com.joylink.order.dto.CheckoutRequest;
import com.joylink.order.dto.ConfirmationView;
import com.joylink.order.dto.CreateOrderRequest;
import com.joylink.order.dto.OrderQuery;
import com.joylink.order.dto.OrderSummary;
import com.joylink.order.dto.OrderView;
import com.joylink.order.dto.TrackingRequest;
import com.joylink.order.enums.CancelReason;
import com.joylink.order.service.OrderService;
import com.joylink.shared.error.BusinessException;
import com.joylink.shared.error.ErrorCode;
import com.joylink.shared.web.RequestIdFilter;
import com.joylink.shared.web.response.ApiResponse;
import com.joylink.shared.web.response.PageResult;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class OrderController {
    private final OrderService orders;

    @PutMapping("/checkout-confirmations/{key}")
    public ApiResponse<ConfirmationView> confirm(@AuthenticationPrincipal AccountPrincipal principal,
            @PathVariable UUID key, @Valid @RequestBody CheckoutRequest input, HttpServletRequest request) {
        return ApiResponse.ok(orders.confirm(principal.getAccountId(), principal.getAuthVersion(), key, input),
                RequestIdFilter.requestId(request));
    }

    @GetMapping("/checkout-confirmations/{key}")
    public ApiResponse<ConfirmationView> getConfirmation(@AuthenticationPrincipal AccountPrincipal principal,
            @PathVariable UUID key, HttpServletRequest request) {
        return ApiResponse.ok(orders.getConfirmation(principal.getAccountId(), key), RequestIdFilter.requestId(request));
    }

    @PostMapping("/orders")
    public ApiResponse<OrderView> create(@AuthenticationPrincipal AccountPrincipal principal,
            @Valid @RequestBody CreateOrderRequest input, HttpServletRequest request) {
        return ApiResponse.ok(orders.create(principal.getAccountId(), principal.getAuthVersion(), input),
                RequestIdFilter.requestId(request));
    }

    @GetMapping("/orders")
    public ApiResponse<PageResult<OrderSummary>> list(@AuthenticationPrincipal AccountPrincipal principal,
            @Valid @ModelAttribute OrderQuery query, HttpServletRequest request) {
        return ApiResponse.ok(orders.list(principal.getAccountId(), query), RequestIdFilter.requestId(request));
    }

    @GetMapping("/orders/{orderId}")
    public ApiResponse<OrderView> get(@AuthenticationPrincipal AccountPrincipal principal,
            @PathVariable long orderId, HttpServletRequest request) {
        return ApiResponse.ok(orders.get(principal.getAccountId(), orderId), RequestIdFilter.requestId(request));
    }

    @PostMapping("/orders/{orderId}/payment")
    public ApiResponse<OrderView> pay(@AuthenticationPrincipal AccountPrincipal principal,
            @PathVariable long orderId, HttpServletRequest request) {
        var result = orders.pay(principal.getAccountId(), principal.getAuthVersion(), orderId);
        // 服务已提交到期取消；此处抛错只转换 HTTP 响应，不回滚业务结果。
        if (result.order().paymentResult() == null && result.order().cancelReason() == CancelReason.PAYMENT_TIMEOUT) {
            throw new BusinessException(ErrorCode.PAYMENT_DEADLINE_PASSED);
        }
        return ApiResponse.ok(result, RequestIdFilter.requestId(request));
    }

    @PostMapping("/orders/{orderId}/cancellation")
    public ApiResponse<OrderView> cancel(@AuthenticationPrincipal AccountPrincipal principal,
            @PathVariable long orderId, HttpServletRequest request) {
        return ApiResponse.ok(orders.cancel(principal.getAccountId(), principal.getAuthVersion(), orderId),
                RequestIdFilter.requestId(request));
    }

    @PostMapping("/orders/{orderId}/receipt")
    public ApiResponse<OrderView> receive(@AuthenticationPrincipal AccountPrincipal principal,
            @PathVariable long orderId, HttpServletRequest request) {
        return ApiResponse.ok(orders.receive(principal.getAccountId(), principal.getAuthVersion(), orderId),
                RequestIdFilter.requestId(request));
    }

    @PostMapping("/orders/{orderId}/return")
    public ApiResponse<OrderView> submitReturn(@AuthenticationPrincipal AccountPrincipal principal,
            @PathVariable long orderId, @Valid @RequestBody TrackingRequest input, HttpServletRequest request) {
        return ApiResponse.ok(orders.submitReturn(principal.getAccountId(), principal.getAuthVersion(), orderId, input),
                RequestIdFilter.requestId(request));
    }
}
