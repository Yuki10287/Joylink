package com.joylink.order.shipment.controller;

import com.joylink.order.dto.OrderPage;
import com.joylink.order.dto.OrderResponse;
import com.joylink.order.model.OrderStatus;
import com.joylink.order.shipment.dto.ShipmentRequest;
import com.joylink.order.shipment.service.ShipmentService;
import com.joylink.shared.security.CurrentUser;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin/orders")
public class AdminOrderController {
    private final CurrentUser currentUser;
    private final ShipmentService service;

    public AdminOrderController(CurrentUser currentUser, ShipmentService service) {
        this.currentUser = currentUser;
        this.service = service;
    }

    @GetMapping
    public OrderPage list(HttpServletRequest request,
            @RequestParam(required = false) OrderStatus status,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size) {
        currentUser.requireAdminId(request);
        return service.list(status, page, size);
    }

    @GetMapping("/{orderId}")
    public OrderResponse get(@PathVariable long orderId, HttpServletRequest request) {
        currentUser.requireAdminId(request);
        return service.get(orderId);
    }

    @PostMapping("/{orderId}/shipment")
    public OrderResponse ship(@PathVariable long orderId, @Valid @RequestBody ShipmentRequest body,
            HttpServletRequest request) {
        return service.ship(currentUser.requireAdminId(request), orderId, body.carrier(), body.trackingNo());
    }
}
