package com.joylink.order.controller;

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
}
