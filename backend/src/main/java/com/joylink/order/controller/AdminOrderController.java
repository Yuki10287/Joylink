package com.joylink.order.controller;

import com.joylink.account.security.AccountPrincipal;
import com.joylink.order.dto.TrackingRequest;
import com.joylink.order.dto.ReturnCompletionRequest;

import com.joylink.order.dto.OrderQuery;
import com.joylink.order.dto.OrderSummary;
import com.joylink.order.dto.OrderView;
import com.joylink.order.service.OrderService;
import com.joylink.shared.web.RequestIdFilter;
import com.joylink.shared.web.response.ApiResponse;
import com.joylink.shared.web.response.PageResult;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/orders")
@RequiredArgsConstructor
public class AdminOrderController {
    private final OrderService orders;

    @GetMapping
    public ApiResponse<PageResult<OrderSummary>> list(@Valid @ModelAttribute OrderQuery query,
            HttpServletRequest request) {
        return ApiResponse.ok(orders.listForAdmin(query), RequestIdFilter.requestId(request));
    }

    @GetMapping("/{orderId}")
    public ApiResponse<OrderView> get(@PathVariable long orderId, HttpServletRequest request) {
        return ApiResponse.ok(orders.getForAdmin(orderId), RequestIdFilter.requestId(request));
    }

    @PostMapping("/{orderId}/shipment")
    public ApiResponse<OrderView> ship(@AuthenticationPrincipal AccountPrincipal principal,
            @PathVariable long orderId, @Valid @RequestBody TrackingRequest input, HttpServletRequest request) {
        return ApiResponse.ok(orders.ship(principal.getAccountId(), principal.getAuthVersion(), orderId, input),
                RequestIdFilter.requestId(request));
    }

    @PostMapping("/{orderId}/return-completion")
    public ApiResponse<OrderView> completeReturn(@AuthenticationPrincipal AccountPrincipal principal,
            @PathVariable long orderId, @RequestBody(required = false) ReturnCompletionRequest input,
            HttpServletRequest request) {
        return ApiResponse.ok(orders.completeReturn(principal.getAccountId(), principal.getAuthVersion(), orderId),
                RequestIdFilter.requestId(request));
    }
}
