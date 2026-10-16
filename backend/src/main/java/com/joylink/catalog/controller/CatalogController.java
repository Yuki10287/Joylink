package com.joylink.catalog.controller;

import com.joylink.catalog.dto.CategoryView;
import com.joylink.catalog.dto.GameQuery;
import com.joylink.catalog.dto.PublicGameView;
import com.joylink.catalog.service.CatalogService;
import com.joylink.shared.web.RequestIdFilter;
import com.joylink.shared.web.response.ApiResponse;
import com.joylink.shared.web.response.PageResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "公开目录", description = "访客可访问；具体操作范围见接口说明。")
@RestController
@RequestMapping(value = "/api", produces = MediaType.APPLICATION_JSON_VALUE)
@RequiredArgsConstructor
public class CatalogController {
    private final CatalogService catalog;

    @Operation(operationId = "listPublicCategories", summary = "查看启用的分类", description = "公开接口。")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "请求成功", useReturnTypeSchema = true)
    @GetMapping("/categories")
    public ApiResponse<List<CategoryView>> categories(HttpServletRequest request) {
        return ApiResponse.ok(catalog.listCategories(true), RequestIdFilter.requestId(request));
    }

    @Operation(operationId = "listPublicGames", summary = "分页查询公开游戏", description = "公开接口，仅返回已上架且分类启用的游戏。")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "请求成功", useReturnTypeSchema = true)
    @GetMapping("/games")
    public ApiResponse<PageResult<PublicGameView>> games(@ParameterObject @Valid @ModelAttribute GameQuery query, HttpServletRequest request) {
        var page = catalog.listGames(query, true);
        return ApiResponse.ok(new PageResult<>(page.list().stream().map(PublicGameView::from).toList(),
                page.total(), page.page(), page.pageSize()), RequestIdFilter.requestId(request));
    }

    @Operation(operationId = "getPublicGame", summary = "查看公开游戏", description = "公开接口，游戏未公开或不存在时返回 404。")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "请求成功", useReturnTypeSchema = true)
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", ref = "#/components/responses/Error404")
    @GetMapping("/games/{id}")
    public ApiResponse<PublicGameView> game(@Parameter(schema = @Schema(implementation = String.class, pattern = "^[0-9]+$")) @PathVariable long id, HttpServletRequest request) {
        return ApiResponse.ok(PublicGameView.from(catalog.getGame(id, true)), RequestIdFilter.requestId(request));
    }
}
