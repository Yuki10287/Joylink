package com.joylink.account.controller;

import com.joylink.account.dto.AccountProfile;
import com.joylink.account.dto.LoginRequest;
import com.joylink.account.dto.RegisterRequest;
import com.joylink.account.security.AccountPrincipal;
import com.joylink.account.service.AccountService;
import com.joylink.shared.web.RequestIdFilter;
import com.joylink.shared.web.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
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

@Tag(name = "认证", description = "访客可访问；具体操作范围见接口说明。")
@RestController
@RequestMapping(value = "/api/auth", produces = MediaType.APPLICATION_JSON_VALUE)
@RequiredArgsConstructor
public class AuthController {
    private final AccountService accounts;
    private final AuthenticationManager authenticationManager;
    private final SessionAuthenticationStrategy sessionStrategy;
    private final SecurityContextRepository contextRepository;
    private final LogoutHandler logoutHandler;

    @Operation(operationId = "getCsrfToken", summary = "获取 CSRF Cookie", description = "公开接口；响应设置 XSRF-TOKEN Cookie，data 为 null。")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "请求成功", useReturnTypeSchema = true)
    @GetMapping("/csrf")
    public ApiResponse<Void> csrf(HttpServletRequest request) {
        return ApiResponse.ok(RequestIdFilter.requestId(request));
    }

    @PostMapping("/register")
    @Operation(operationId = "registerAccount", summary = "注册顾客账户", description = "公开接口，但仍需 CSRF 凭据；成功后不会自动登录。用户名重复返回 USERNAME_ALREADY_EXISTS。")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "201", description = "请求成功", useReturnTypeSchema = true)
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", ref = "#/components/responses/Error409")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<AccountProfile> register(@Valid @RequestBody RegisterRequest input,
            HttpServletRequest request) {
        return ApiResponse.ok(accounts.register(input), RequestIdFilter.requestId(request));
    }

    @Operation(operationId = "loginAccount", summary = "登录", description = "公开接口，但仍需 CSRF 凭据；成功后设置 JSESSIONID，随后重新获取 CSRF Cookie。凭据错误返回 INVALID_CREDENTIALS。")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "请求成功", useReturnTypeSchema = true)
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", ref = "#/components/responses/Error401")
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

    @Operation(operationId = "logoutAccount", summary = "退出登录", description = "顾客或管理员退出当前会话。")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "请求成功", useReturnTypeSchema = true)
    @SecurityRequirement(name = "sessionCookie")
    @PostMapping("/logout")
    public ApiResponse<Void> logout(Authentication authentication, HttpServletRequest request,
            HttpServletResponse response) {
        logoutHandler.logout(request, response, authentication);
        return ApiResponse.ok(RequestIdFilter.requestId(request));
    }
}
