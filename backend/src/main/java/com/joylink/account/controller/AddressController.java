package com.joylink.account.controller;

import com.joylink.account.dto.AddressRequest;
import com.joylink.account.dto.AddressView;
import com.joylink.account.security.AccountPrincipal;
import com.joylink.account.service.AddressService;
import com.joylink.shared.web.RequestIdFilter;
import com.joylink.shared.web.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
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

@Tag(name = "收货地址", description = "仅顾客（CUSTOMER）可访问；具体操作范围见接口说明。")
@SecurityRequirement(name = "sessionCookie")
@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", ref = "#/components/responses/Error403")
@RestController
@RequestMapping(value = "/api/account/addresses", produces = MediaType.APPLICATION_JSON_VALUE)
@RequiredArgsConstructor
public class AddressController {
    private final AddressService addresses;

    @Operation(operationId = "listAccountAddresses", summary = "查看本人地址簿", description = "仅顾客，返回本人地址。")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "请求成功", useReturnTypeSchema = true)
    @GetMapping
    public ApiResponse<List<AddressView>> list(@AuthenticationPrincipal AccountPrincipal principal,
            HttpServletRequest request) {
        return ApiResponse.ok(addresses.list(principal.getAccountId()), RequestIdFilter.requestId(request));
    }

    @Operation(operationId = "getAccountAddress", summary = "查看本人地址", description = "仅顾客，不存在或不属于本人的地址返回 404。")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "请求成功", useReturnTypeSchema = true)
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", ref = "#/components/responses/Error404")
    @GetMapping("/{addressId}")
    public ApiResponse<AddressView> get(@AuthenticationPrincipal AccountPrincipal principal,
            @Parameter(schema = @Schema(implementation = String.class, pattern = "^[0-9]+$")) @PathVariable long addressId, HttpServletRequest request) {
        return ApiResponse.ok(addresses.get(principal.getAccountId(), addressId), RequestIdFilter.requestId(request));
    }

    @PostMapping
    @Operation(operationId = "createAccountAddress", summary = "新增地址", description = "仅顾客，为本人新增地址。")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "201", description = "请求成功", useReturnTypeSchema = true)
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<AddressView> create(@AuthenticationPrincipal AccountPrincipal principal,
            @Valid @RequestBody AddressRequest input, HttpServletRequest request) {
        return ApiResponse.ok(addresses.create(principal.getAccountId(), principal.getAuthVersion(), input),
                RequestIdFilter.requestId(request));
    }

    @Operation(operationId = "updateAccountAddress", summary = "修改地址", description = "仅顾客，修改本人地址。")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "请求成功", useReturnTypeSchema = true)
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", ref = "#/components/responses/Error404")
    @PutMapping("/{addressId}")
    public ApiResponse<AddressView> update(@AuthenticationPrincipal AccountPrincipal principal,
            @Parameter(schema = @Schema(implementation = String.class, pattern = "^[0-9]+$")) @PathVariable long addressId, @Valid @RequestBody AddressRequest input, HttpServletRequest request) {
        return ApiResponse.ok(addresses.update(principal.getAccountId(), principal.getAuthVersion(), addressId, input),
                RequestIdFilter.requestId(request));
    }

    @Operation(operationId = "setDefaultAccountAddress", summary = "设置默认地址", description = "仅顾客，将本人地址设为默认，同时取消原默认标记。重复设置保留原结果。")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "请求成功", useReturnTypeSchema = true)
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", ref = "#/components/responses/Error404")
    @PutMapping("/{addressId}/default")
    public ApiResponse<AddressView> setDefault(@AuthenticationPrincipal AccountPrincipal principal,
            @Parameter(schema = @Schema(implementation = String.class, pattern = "^[0-9]+$")) @PathVariable long addressId,
            HttpServletRequest request) {
        return ApiResponse.ok(addresses.setDefault(principal.getAccountId(), principal.getAuthVersion(), addressId),
                RequestIdFilter.requestId(request));
    }

    @Operation(operationId = "deleteAccountAddress", summary = "删除地址", description = "仅顾客，删除本人地址，不改变历史订单快照。删除默认地址后不自动指定其他地址。")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "请求成功", useReturnTypeSchema = true)
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", ref = "#/components/responses/Error404")
    @DeleteMapping("/{addressId}")
    public ApiResponse<Void> delete(@AuthenticationPrincipal AccountPrincipal principal,
            @Parameter(schema = @Schema(implementation = String.class, pattern = "^[0-9]+$")) @PathVariable long addressId, HttpServletRequest request) {
        addresses.delete(principal.getAccountId(), principal.getAuthVersion(), addressId);
        return ApiResponse.ok(RequestIdFilter.requestId(request));
    }
}
