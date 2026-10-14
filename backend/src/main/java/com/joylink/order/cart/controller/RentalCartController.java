package com.joylink.order.cart.controller;

import jakarta.servlet.http.HttpServletRequest;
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

import com.joylink.account.auth.service.CurrentUser;
import com.joylink.order.cart.dto.AddCartItemRequest;
import com.joylink.order.cart.dto.CartResponse;
import com.joylink.order.cart.dto.UpdateCartRequest;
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
    private final CurrentUser currentUser;

    public RentalCartController(RentalCartService service, CurrentUser currentUser) {
        this.service = service;
        this.currentUser = currentUser;
    }

    @GetMapping
    public CartResponse getCart(HttpServletRequest request) {
        return service.getCart(currentUser.requireId(request));
    }

    @PutMapping
    public CartResponse updateCart(@Valid @RequestBody UpdateCartRequest body,
            HttpServletRequest request) {
        return service.updateRentalDays(currentUser.requireId(request), body.rentalDays());
    }

    @PostMapping("/items")
    public ResponseEntity<CartResponse> addItem(@Valid @RequestBody AddCartItemRequest body,
            HttpServletRequest request) {
        CartResponse response = service.addItem(currentUser.requireId(request), body.gameId());
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @DeleteMapping("/items/{gameId}")
    public CartResponse removeItem(@PathVariable long gameId, HttpServletRequest request) {
        return service.removeItem(currentUser.requireId(request), gameId);
    }

}
