package com.joylink.account.controller;

import com.joylink.account.dto.AccountProfile;
import com.joylink.account.dto.ChangePasswordRequest;
import com.joylink.account.dto.UpdateProfileRequest;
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
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.web.authentication.logout.LogoutHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "账户资料", description = "登录用户可访问；具体操作范围见接口说明。")
@SecurityRequirement(name = "sessionCookie")
@RestController
@RequestMapping(value = "/api/account", produces = MediaType.APPLICATION_JSON_VALUE)
@RequiredArgsConstructor
public class AccountController {
    private final AccountService accounts;
    private final LogoutHandler logoutHandler;

    @Operation(operationId = "getAccountProfile", summary = "查看本人资料", description = "顾客或管理员读取自己的账户资料。")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "请求成功", useReturnTypeSchema = true)
    @GetMapping
    public ApiResponse<AccountProfile> profile(@AuthenticationPrincipal AccountPrincipal principal,
            HttpServletRequest request) {
        return ApiResponse.ok(accounts.getProfile(principal.getAccountId()), RequestIdFilter.requestId(request));
    }

    @Operation(operationId = "updateAccountProfile", summary = "修改本人资料", description = "顾客或管理员修改自己的昵称和邮箱。")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "请求成功", useReturnTypeSchema = true)
    @PutMapping("/profile")
    public ApiResponse<AccountProfile> updateProfile(@AuthenticationPrincipal AccountPrincipal principal,
            @Valid @RequestBody UpdateProfileRequest input, HttpServletRequest request) {
        return ApiResponse.ok(accounts.updateProfile(principal.getAccountId(), principal.getAuthVersion(), input),
                RequestIdFilter.requestId(request));
    }

    @Operation(operationId = "changeAccountPassword", summary = "修改密码", description = "顾客或管理员修改自己的密码；成功后全部旧会话失效。原密码错误返回 CURRENT_PASSWORD_INCORRECT。")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "请求成功", useReturnTypeSchema = true)
    @PutMapping("/password")
    public ApiResponse<Void> changePassword(@AuthenticationPrincipal AccountPrincipal principal,
            @Valid @RequestBody ChangePasswordRequest input, Authentication authentication,
            HttpServletRequest request, HttpServletResponse response) {
        accounts.changePassword(principal.getAccountId(), principal.getAuthVersion(), input);
        logoutHandler.logout(request, response, authentication);
        return ApiResponse.ok(RequestIdFilter.requestId(request));
    }
}
