package com.joylink.order.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.joylink.account.auth.service.CurrentUser;
import com.joylink.order.dto.CreateOrderRequest;
import com.joylink.order.dto.OrderResponse;
import com.joylink.order.dto.OrderPage;
import com.joylink.order.service.RentalOrderService;

/** 当前登录顾客的订单接口。 */
@RestController
@RequestMapping("/api/orders")
public class RentalOrderController {

    private final RentalOrderService service;
    private final CurrentUser currentUser;

    public RentalOrderController(RentalOrderService service, CurrentUser currentUser) {
        this.service = service;
        this.currentUser = currentUser;
    }

    @PostMapping
    public ResponseEntity<OrderResponse> create(@Valid @RequestBody CreateOrderRequest body,
            HttpServletRequest request) {
        OrderResponse response = service.create(currentUser.requireId(request), body.addressId());
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping
    public OrderPage list(HttpServletRequest request,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size) {
        return service.list(currentUser.requireId(request), page, size);
    }

    @PostMapping("/{orderId}/receipt")
    public OrderResponse confirmReceipt(@PathVariable long orderId, HttpServletRequest request) {
        return service.confirmReceipt(currentUser.requireId(request), orderId);
    }

    @GetMapping("/{orderId}")
    public OrderResponse get(@PathVariable long orderId, HttpServletRequest request) {
        return service.getById(currentUser.requireId(request), orderId);
    }

}
