package com.joylink.order.controller;

import com.joylink.account.security.AccountPrincipal;
import com.joylink.order.dto.CartView;
import com.joylink.order.dto.RentalDaysRequest;
import com.joylink.order.service.CartService;
import com.joylink.shared.web.RequestIdFilter;
import com.joylink.shared.web.response.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/cart")
@RequiredArgsConstructor
public class CartController {
    private final CartService carts;

    @GetMapping
    public ApiResponse<CartView> get(@AuthenticationPrincipal AccountPrincipal principal, HttpServletRequest request) {
        return ApiResponse.ok(carts.get(principal.getAccountId()), RequestIdFilter.requestId(request));
    }

    @PutMapping("/items/{gameId}")
    public ApiResponse<CartView> add(@AuthenticationPrincipal AccountPrincipal principal,
            @PathVariable long gameId, HttpServletRequest request) {
        return ApiResponse.ok(carts.add(principal.getAccountId(), principal.getAuthVersion(), gameId),
                RequestIdFilter.requestId(request));
    }

    @DeleteMapping("/items/{gameId}")
    public ApiResponse<CartView> remove(@AuthenticationPrincipal AccountPrincipal principal,
            @PathVariable long gameId, HttpServletRequest request) {
        return ApiResponse.ok(carts.remove(principal.getAccountId(), principal.getAuthVersion(), gameId),
                RequestIdFilter.requestId(request));
    }

    @PutMapping("/rental-days")
    public ApiResponse<CartView> changeRentalDays(@AuthenticationPrincipal AccountPrincipal principal,
            @Valid @RequestBody RentalDaysRequest input, HttpServletRequest request) {
        return ApiResponse.ok(carts.changeRentalDays(principal.getAccountId(), principal.getAuthVersion(), input),
                RequestIdFilter.requestId(request));
    }
}
