package com.joylink.account.controller;

import com.joylink.account.dto.AccountProfile;
import com.joylink.account.dto.LoginRequest;
import com.joylink.account.dto.RegisterRequest;
import com.joylink.account.security.AccountPrincipal;
import com.joylink.account.service.AccountService;
import com.joylink.shared.web.RequestIdFilter;
import com.joylink.shared.web.response.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.logout.LogoutHandler;
import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {
    private final AccountService accounts;
    private final AuthenticationManager authenticationManager;
    private final SessionAuthenticationStrategy sessionStrategy;
    private final SecurityContextRepository contextRepository;
    private final LogoutHandler logoutHandler;

    @GetMapping("/csrf")
    public ApiResponse<Void> csrf(HttpServletRequest request) {
        return ApiResponse.ok(RequestIdFilter.requestId(request));
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<AccountProfile> register(@Valid @RequestBody RegisterRequest input,
            HttpServletRequest request) {
        return ApiResponse.ok(accounts.register(input), RequestIdFilter.requestId(request));
    }

    @PostMapping("/login")
    public ApiResponse<AccountProfile> login(@Valid @RequestBody LoginRequest input,
            HttpServletRequest request, HttpServletResponse response) {
        var authentication = authenticationManager.authenticate(
                UsernamePasswordAuthenticationToken.unauthenticated(input.getUsername(), input.getPassword()));
        var principal = (AccountPrincipal) authentication.getPrincipal();
        var profile = accounts.getProfile(principal.getAccountId());
        sessionStrategy.onAuthentication(authentication, request, response);
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);
        contextRepository.saveContext(context, request, response);
        return ApiResponse.ok(profile, RequestIdFilter.requestId(request));
    }

    @PostMapping("/logout")
    public ApiResponse<Void> logout(Authentication authentication, HttpServletRequest request,
            HttpServletResponse response) {
        logoutHandler.logout(request, response, authentication);
        return ApiResponse.ok(RequestIdFilter.requestId(request));
    }
}
