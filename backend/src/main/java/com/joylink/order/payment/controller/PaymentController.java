package com.joylink.order.payment.controller;

import com.joylink.order.payment.dto.PaymentRequest;
import com.joylink.order.payment.service.PaymentResult;
import com.joylink.order.payment.service.PaymentService;
import com.joylink.shared.security.CurrentUser;
import com.joylink.shared.web.ApiError;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 当前登录顾客的本地模拟支付接口。 */
@RestController
@RequestMapping("/api/orders/{orderId}/payment")
public class PaymentController {

    private final PaymentService service;
    private final CurrentUser currentUser;

    public PaymentController(PaymentService service, CurrentUser currentUser) {
        this.service = service;
        this.currentUser = currentUser;
    }

    @PostMapping
    public ResponseEntity<?> pay(@PathVariable long orderId,
            @Valid @RequestBody PaymentRequest body, HttpServletRequest request) {
        PaymentResult result = service.pay(currentUser.requireId(request), orderId, body.requestNo());
        if (result.success()) {
            return ResponseEntity.ok(result.response());
        }
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(new ApiError(result.failureCode(), result.failureMessage(),
                        result.response().requestNo()));
    }

    @GetMapping("/request")
    public PaymentRequest paymentRequest(@PathVariable long orderId, HttpServletRequest request) {
        return new PaymentRequest(service.requestNo(currentUser.requireId(request), orderId));
    }

}
