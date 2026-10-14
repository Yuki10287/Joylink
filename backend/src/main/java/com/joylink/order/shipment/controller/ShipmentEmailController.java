package com.joylink.order.shipment.controller;

import com.joylink.notification.dto.EmailDeliveryResponse;
import com.joylink.order.shipment.service.ShipmentService;
import com.joylink.shared.security.CurrentUser;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin/orders/{orderId}/shipment-email")
public class ShipmentEmailController {
    private final CurrentUser currentUser;
    private final ShipmentService service;

    public ShipmentEmailController(CurrentUser currentUser, ShipmentService service) {
        this.currentUser = currentUser;
        this.service = service;
    }

    @GetMapping
    public EmailDeliveryResponse get(@PathVariable long orderId, HttpServletRequest request) {
        currentUser.requireAdminId(request);
        return service.getEmail(orderId);
    }

    @PostMapping
    public EmailDeliveryResponse send(@PathVariable long orderId, HttpServletRequest request) {
        currentUser.requireAdminId(request);
        return service.sendEmail(orderId);
    }
}
