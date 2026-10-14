package com.joylink.order.controller;

import java.util.List;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.joylink.account.auth.controller.AuthController;
import com.joylink.order.dto.CreateOrderRequest;
import com.joylink.order.dto.OrderResponse;
import com.joylink.order.exception.OrderUnauthenticatedException;
import com.joylink.order.service.RentalOrderService;

/** 当前登录顾客的订单接口。 */
@RestController
@RequestMapping("/api/orders")
public class RentalOrderController {

    private final RentalOrderService service;

    public RentalOrderController(RentalOrderService service) {
        this.service = service;
    }

    @PostMapping
    public ResponseEntity<OrderResponse> create(@Valid @RequestBody CreateOrderRequest body,
            HttpServletRequest request) {
        OrderResponse response = service.create(requireUserId(request), body.addressId());
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping
    public List<OrderResponse> list(HttpServletRequest request) {
        return service.list(requireUserId(request));
    }

    @GetMapping("/{orderId}")
    public OrderResponse get(@PathVariable long orderId, HttpServletRequest request) {
        return service.getById(requireUserId(request), orderId);
    }

    private long requireUserId(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session == null) {
            throw new OrderUnauthenticatedException();
        }
        Object value = session.getAttribute(AuthController.SESSION_USER_ID);
        if (value instanceof Number number && number.longValue() > 0) {
            return number.longValue();
        }
        throw new OrderUnauthenticatedException();
    }
}
