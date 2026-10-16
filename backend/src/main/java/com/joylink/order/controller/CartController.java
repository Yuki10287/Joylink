package com.joylink.order.controller;

import com.joylink.account.security.AccountPrincipal;
import com.joylink.order.dto.CartView;
import com.joylink.order.dto.RentalDaysRequest;
import com.joylink.order.service.CartService;
import com.joylink.shared.web.RequestIdFilter;
import com.joylink.shared.web.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "租赁车", description = "仅顾客（CUSTOMER）可访问；具体操作范围见接口说明。")
@SecurityRequirement(name = "sessionCookie")
@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", ref = "#/components/responses/Error403")
@RestController
@RequestMapping(value = "/api/cart", produces = MediaType.APPLICATION_JSON_VALUE)
@RequiredArgsConstructor
public class CartController {
    private final CartService carts;

    @Operation(operationId = "getCart", summary = "查看本人租赁车", description = "仅顾客。")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "请求成功", useReturnTypeSchema = true)
    @GetMapping
    public ApiResponse<CartView> get(@AuthenticationPrincipal AccountPrincipal principal, HttpServletRequest request) {
        return ApiResponse.ok(carts.get(principal.getAccountId()), RequestIdFilter.requestId(request));
    }

    @Operation(operationId = "addCartGame", summary = "将游戏加入租赁车", description = "仅顾客，同款重复添加不增加数量；不可租时返回 GAME_NOT_RENTABLE。")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "请求成功", useReturnTypeSchema = true)
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", ref = "#/components/responses/Error404")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", ref = "#/components/responses/Error409")
    @PutMapping("/items/{gameId}")
    public ApiResponse<CartView> add(@AuthenticationPrincipal AccountPrincipal principal,
            @Parameter(schema = @Schema(implementation = String.class, pattern = "^[0-9]+$")) @PathVariable long gameId, HttpServletRequest request) {
        return ApiResponse.ok(carts.add(principal.getAccountId(), principal.getAuthVersion(), gameId),
                RequestIdFilter.requestId(request));
    }

    @Operation(operationId = "removeCartGame", summary = "移出租赁车游戏", description = "仅顾客，重复移除保持成功。")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "请求成功", useReturnTypeSchema = true)
    @DeleteMapping("/items/{gameId}")
    public ApiResponse<CartView> remove(@AuthenticationPrincipal AccountPrincipal principal,
            @Parameter(schema = @Schema(implementation = String.class, pattern = "^[0-9]+$")) @PathVariable long gameId, HttpServletRequest request) {
        return ApiResponse.ok(carts.remove(principal.getAccountId(), principal.getAuthVersion(), gameId),
                RequestIdFilter.requestId(request));
    }

    @Operation(operationId = "updateCartRentalDays", summary = "修改租赁天数", description = "仅顾客，整单租期为 3～30 天。")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "请求成功", useReturnTypeSchema = true)
    @PutMapping("/rental-days")
    public ApiResponse<CartView> changeRentalDays(@AuthenticationPrincipal AccountPrincipal principal,
            @Valid @RequestBody RentalDaysRequest input, HttpServletRequest request) {
        return ApiResponse.ok(carts.changeRentalDays(principal.getAccountId(), principal.getAuthVersion(), input),
                RequestIdFilter.requestId(request));
    }
}
