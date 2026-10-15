package com.joylink.account.controller;

import com.joylink.account.dto.AddressRequest;
import com.joylink.account.dto.AddressView;
import com.joylink.account.security.AccountPrincipal;
import com.joylink.account.service.AddressService;
import com.joylink.shared.web.RequestIdFilter;
import com.joylink.shared.web.response.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/account/addresses")
@RequiredArgsConstructor
public class AddressController {
    private final AddressService addresses;

    @GetMapping
    public ApiResponse<List<AddressView>> list(@AuthenticationPrincipal AccountPrincipal principal,
            HttpServletRequest request) {
        return ApiResponse.ok(addresses.list(principal.getAccountId()), RequestIdFilter.requestId(request));
    }

    @GetMapping("/{addressId}")
    public ApiResponse<AddressView> get(@AuthenticationPrincipal AccountPrincipal principal,
            @PathVariable long addressId, HttpServletRequest request) {
        return ApiResponse.ok(addresses.get(principal.getAccountId(), addressId), RequestIdFilter.requestId(request));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<AddressView> create(@AuthenticationPrincipal AccountPrincipal principal,
            @Valid @RequestBody AddressRequest input, HttpServletRequest request) {
        return ApiResponse.ok(addresses.create(principal.getAccountId(), principal.getAuthVersion(), input),
                RequestIdFilter.requestId(request));
    }

    @PutMapping("/{addressId}")
    public ApiResponse<AddressView> update(@AuthenticationPrincipal AccountPrincipal principal,
            @PathVariable long addressId, @Valid @RequestBody AddressRequest input, HttpServletRequest request) {
        return ApiResponse.ok(addresses.update(principal.getAccountId(), principal.getAuthVersion(), addressId, input),
                RequestIdFilter.requestId(request));
    }

    @DeleteMapping("/{addressId}")
    public ApiResponse<Void> delete(@AuthenticationPrincipal AccountPrincipal principal,
            @PathVariable long addressId, HttpServletRequest request) {
        addresses.delete(principal.getAccountId(), principal.getAuthVersion(), addressId);
        return ApiResponse.ok(RequestIdFilter.requestId(request));
    }
}
