package com.joylink.order.cart.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.joylink.account.auth.controller.AuthController;
import com.joylink.order.cart.dto.AddCartItemRequest;
import com.joylink.order.cart.dto.CartResponse;
import com.joylink.order.cart.dto.UpdateCartRequest;
import com.joylink.order.cart.exception.CartUnauthenticatedException;
import com.joylink.order.cart.service.RentalCartService;

/**
 * 当前登录用户的租赁车接口。
 *
 * AI 辅助：接口骨架经 Codex 协助整理，Session 用户隔离和状态码作为项目约定复核。
 */
@RestController
@RequestMapping("/api/cart")
public class RentalCartController {

    private final RentalCartService service;

    public RentalCartController(RentalCartService service) {
        this.service = service;
    }

    @GetMapping
    public CartResponse getCart(HttpServletRequest request) {
        return service.getCart(requireUserId(request));
    }

    @PutMapping
    public CartResponse updateCart(@Valid @RequestBody UpdateCartRequest body,
            HttpServletRequest request) {
        return service.updateRentalDays(requireUserId(request), body.rentalDays());
    }

    @PostMapping("/items")
    public ResponseEntity<CartResponse> addItem(@Valid @RequestBody AddCartItemRequest body,
            HttpServletRequest request) {
        CartResponse response = service.addItem(requireUserId(request), body.gameId());
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @DeleteMapping("/items/{gameId}")
    public CartResponse removeItem(@PathVariable long gameId, HttpServletRequest request) {
        return service.removeItem(requireUserId(request), gameId);
    }

    private long requireUserId(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session == null) {
            throw new CartUnauthenticatedException();
        }
        Object value = session.getAttribute(AuthController.SESSION_USER_ID);
        if (value instanceof Number number && number.longValue() > 0) {
            return number.longValue();
        }
        throw new CartUnauthenticatedException();
    }
}
