package com.joylink.order.payment.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.joylink.account.auth.controller.AuthController;
import com.joylink.order.payment.dto.PaymentError;
import com.joylink.order.payment.dto.PaymentRequest;
import com.joylink.order.payment.dto.PaymentResponse;
import com.joylink.order.payment.exception.PaymentUnauthenticatedException;
import com.joylink.order.payment.service.PaymentResult;
import com.joylink.order.payment.service.PaymentService;

/** 当前登录顾客的本地模拟支付接口。 */
@RestController
@RequestMapping("/api/orders/{orderId}/payment")
public class PaymentController {

    private final PaymentService service;

    public PaymentController(PaymentService service) {
        this.service = service;
    }

    @PostMapping
    public ResponseEntity<?> pay(@PathVariable long orderId,
            @Valid @RequestBody PaymentRequest body, HttpServletRequest request) {
        PaymentResult result = service.pay(requireUserId(request), orderId, body.requestNo());
        if (result.success()) {
            return ResponseEntity.ok(result.response());
        }
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(new PaymentError(result.failureCode(), result.failureMessage(),
                        result.response().requestNo()));
    }

    private long requireUserId(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session == null) {
            throw new PaymentUnauthenticatedException();
        }
        Object value = session.getAttribute(AuthController.SESSION_USER_ID);
        if (value instanceof Number number && number.longValue() > 0) {
            return number.longValue();
        }
        throw new PaymentUnauthenticatedException();
    }
}
