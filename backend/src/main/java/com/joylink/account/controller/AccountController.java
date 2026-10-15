package com.joylink.account.controller;

import com.joylink.account.dto.AccountProfile;
import com.joylink.account.dto.ChangePasswordRequest;
import com.joylink.account.dto.UpdateProfileRequest;
import com.joylink.account.security.AccountPrincipal;
import com.joylink.account.service.AccountService;
import com.joylink.shared.web.RequestIdFilter;
import com.joylink.shared.web.response.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.web.authentication.logout.LogoutHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/account")
@RequiredArgsConstructor
public class AccountController {
    private final AccountService accounts;
    private final LogoutHandler logoutHandler;

    @GetMapping
    public ApiResponse<AccountProfile> profile(@AuthenticationPrincipal AccountPrincipal principal,
            HttpServletRequest request) {
        return ApiResponse.ok(accounts.getProfile(principal.getAccountId()), RequestIdFilter.requestId(request));
    }

    @PutMapping("/profile")
    public ApiResponse<AccountProfile> updateProfile(@AuthenticationPrincipal AccountPrincipal principal,
            @Valid @RequestBody UpdateProfileRequest input, HttpServletRequest request) {
        return ApiResponse.ok(accounts.updateProfile(principal.getAccountId(), principal.getAuthVersion(), input),
                RequestIdFilter.requestId(request));
    }

    @PutMapping("/password")
    public ApiResponse<Void> changePassword(@AuthenticationPrincipal AccountPrincipal principal,
            @Valid @RequestBody ChangePasswordRequest input, Authentication authentication,
            HttpServletRequest request, HttpServletResponse response) {
        accounts.changePassword(principal.getAccountId(), principal.getAuthVersion(), input);
        logoutHandler.logout(request, response, authentication);
        return ApiResponse.ok(RequestIdFilter.requestId(request));
    }
}
