package com.joylink.catalog.controller;

import com.joylink.account.security.AccountPrincipal;
import com.joylink.catalog.dto.CategoryRequest;
import com.joylink.catalog.dto.CategoryView;
import com.joylink.catalog.dto.CreateGameRequest;
import com.joylink.catalog.dto.GameQuery;
import com.joylink.catalog.dto.GameRequest;
import com.joylink.catalog.dto.GameView;
import com.joylink.catalog.dto.StockRequest;
import com.joylink.catalog.service.CatalogService;
import com.joylink.shared.web.RequestIdFilter;
import com.joylink.shared.web.response.ApiResponse;
import com.joylink.shared.web.response.PageResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "目录管理", description = "仅管理员（ADMIN）可访问；具体操作范围见接口说明。")
@SecurityRequirement(name = "sessionCookie")
@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", ref = "#/components/responses/Error403")
@RestController
@RequestMapping(value = "/api/admin", produces = MediaType.APPLICATION_JSON_VALUE)
@RequiredArgsConstructor
public class AdminCatalogController {
    private final CatalogService catalog;

    @Operation(operationId = "listAdminCategories", summary = "查看全部分类", description = "仅管理员，包含停用的分类。")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "请求成功", useReturnTypeSchema = true)
    @GetMapping("/categories")
    public ApiResponse<List<CategoryView>> categories(HttpServletRequest request) {
        return ApiResponse.ok(catalog.listCategories(false), RequestIdFilter.requestId(request));
    }

    @PostMapping("/categories")
    @Operation(operationId = "createCategory", summary = "新增分类", description = "仅管理员。")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "201", description = "请求成功", useReturnTypeSchema = true)
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<CategoryView> createCategory(@AuthenticationPrincipal AccountPrincipal principal,
            @Valid @RequestBody CategoryRequest input, HttpServletRequest request) {
        return ApiResponse.ok(catalog.createCategory(principal.getAccountId(), input), RequestIdFilter.requestId(request));
    }

    @Operation(operationId = "updateCategory", summary = "修改分类", description = "仅管理员。")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "请求成功", useReturnTypeSchema = true)
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", ref = "#/components/responses/Error404")
    @PutMapping("/categories/{id}")
    public ApiResponse<CategoryView> updateCategory(@AuthenticationPrincipal AccountPrincipal principal,
            @Parameter(schema = @Schema(implementation = String.class, pattern = "^[0-9]+$")) @PathVariable long id, @Valid @RequestBody CategoryRequest input, HttpServletRequest request) {
        return ApiResponse.ok(catalog.updateCategory(principal.getAccountId(), id, input), RequestIdFilter.requestId(request));
    }

    @Operation(operationId = "deleteCategory", summary = "删除空分类", description = "仅管理员，分类中仍有游戏时返回 CATEGORY_NOT_EMPTY。")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "请求成功", useReturnTypeSchema = true)
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", ref = "#/components/responses/Error404")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", ref = "#/components/responses/Error409")
    @DeleteMapping("/categories/{id}")
    public ApiResponse<Void> deleteCategory(@AuthenticationPrincipal AccountPrincipal principal,
            @Parameter(schema = @Schema(implementation = String.class, pattern = "^[0-9]+$")) @PathVariable long id, HttpServletRequest request) {
        catalog.deleteCategory(principal.getAccountId(), id);
        return ApiResponse.ok(RequestIdFilter.requestId(request));
    }

    @Operation(operationId = "listAdminGames", summary = "分页查询全部游戏", description = "仅管理员，包含下架游戏和内部库存。")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "请求成功", useReturnTypeSchema = true)
    @GetMapping("/games")
    public ApiResponse<PageResult<GameView>> games(@ParameterObject @Valid @ModelAttribute GameQuery query, HttpServletRequest request) {
        return ApiResponse.ok(catalog.listGames(query, false), RequestIdFilter.requestId(request));
    }

    @Operation(operationId = "getAdminGame", summary = "查看游戏及内部库存", description = "仅管理员。")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "请求成功", useReturnTypeSchema = true)
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", ref = "#/components/responses/Error404")
    @GetMapping("/games/{id}")
    public ApiResponse<GameView> game(@Parameter(schema = @Schema(implementation = String.class, pattern = "^[0-9]+$")) @PathVariable long id, HttpServletRequest request) {
        return ApiResponse.ok(catalog.getGame(id, false), RequestIdFilter.requestId(request));
    }

    @PostMapping("/games")
    @Operation(operationId = "createGame", summary = "新增游戏", description = "仅管理员，分类必须存在。")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "201", description = "请求成功", useReturnTypeSchema = true)
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", ref = "#/components/responses/Error404")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<GameView> createGame(@AuthenticationPrincipal AccountPrincipal principal,
            @Valid @RequestBody CreateGameRequest input, HttpServletRequest request) {
        return ApiResponse.ok(catalog.createGame(principal.getAccountId(), input), RequestIdFilter.requestId(request));
    }

    @Operation(operationId = "updateGame", summary = "修改游戏资料", description = "仅管理员，游戏及目标分类必须存在。")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "请求成功", useReturnTypeSchema = true)
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", ref = "#/components/responses/Error404")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "503", ref = "#/components/responses/Error503")
    @PutMapping("/games/{id}")
    public ApiResponse<GameView> updateGame(@AuthenticationPrincipal AccountPrincipal principal,
            @Parameter(schema = @Schema(implementation = String.class, pattern = "^[0-9]+$")) @PathVariable long id, @Valid @RequestBody GameRequest input, HttpServletRequest request) {
        return ApiResponse.ok(catalog.updateGame(principal.getAccountId(), id, input), RequestIdFilter.requestId(request));
    }

    @Operation(operationId = "changeGameStock", summary = "调整总库存", description = "仅管理员，总库存低于占用量时返回 STOCK_BELOW_OCCUPIED。")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "请求成功", useReturnTypeSchema = true)
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", ref = "#/components/responses/Error404")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", ref = "#/components/responses/Error409")
    @PutMapping("/games/{id}/stock")
    public ApiResponse<GameView> changeStock(@AuthenticationPrincipal AccountPrincipal principal,
            @Parameter(schema = @Schema(implementation = String.class, pattern = "^[0-9]+$")) @PathVariable long id, @Valid @RequestBody StockRequest input, HttpServletRequest request) {
        return ApiResponse.ok(catalog.changeStock(principal.getAccountId(), id, input), RequestIdFilter.requestId(request));
    }
}
