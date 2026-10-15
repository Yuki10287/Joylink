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
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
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

@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
public class AdminCatalogController {
    private final CatalogService catalog;

    @GetMapping("/categories")
    public ApiResponse<List<CategoryView>> categories(HttpServletRequest request) {
        return ApiResponse.ok(catalog.listCategories(false), RequestIdFilter.requestId(request));
    }

    @PostMapping("/categories")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<CategoryView> createCategory(@AuthenticationPrincipal AccountPrincipal principal,
            @Valid @RequestBody CategoryRequest input, HttpServletRequest request) {
        return ApiResponse.ok(catalog.createCategory(principal.getAccountId(), input), RequestIdFilter.requestId(request));
    }

    @PutMapping("/categories/{id}")
    public ApiResponse<CategoryView> updateCategory(@AuthenticationPrincipal AccountPrincipal principal,
            @PathVariable long id, @Valid @RequestBody CategoryRequest input, HttpServletRequest request) {
        return ApiResponse.ok(catalog.updateCategory(principal.getAccountId(), id, input), RequestIdFilter.requestId(request));
    }

    @DeleteMapping("/categories/{id}")
    public ApiResponse<Void> deleteCategory(@AuthenticationPrincipal AccountPrincipal principal,
            @PathVariable long id, HttpServletRequest request) {
        catalog.deleteCategory(principal.getAccountId(), id);
        return ApiResponse.ok(RequestIdFilter.requestId(request));
    }

    @GetMapping("/games")
    public ApiResponse<PageResult<GameView>> games(@Valid @ModelAttribute GameQuery query, HttpServletRequest request) {
        return ApiResponse.ok(catalog.listGames(query, false), RequestIdFilter.requestId(request));
    }

    @GetMapping("/games/{id}")
    public ApiResponse<GameView> game(@PathVariable long id, HttpServletRequest request) {
        return ApiResponse.ok(catalog.getGame(id, false), RequestIdFilter.requestId(request));
    }

    @PostMapping("/games")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<GameView> createGame(@AuthenticationPrincipal AccountPrincipal principal,
            @Valid @RequestBody CreateGameRequest input, HttpServletRequest request) {
        return ApiResponse.ok(catalog.createGame(principal.getAccountId(), input), RequestIdFilter.requestId(request));
    }

    @PutMapping("/games/{id}")
    public ApiResponse<GameView> updateGame(@AuthenticationPrincipal AccountPrincipal principal,
            @PathVariable long id, @Valid @RequestBody GameRequest input, HttpServletRequest request) {
        return ApiResponse.ok(catalog.updateGame(principal.getAccountId(), id, input), RequestIdFilter.requestId(request));
    }

    @PutMapping("/games/{id}/stock")
    public ApiResponse<GameView> changeStock(@AuthenticationPrincipal AccountPrincipal principal,
            @PathVariable long id, @Valid @RequestBody StockRequest input, HttpServletRequest request) {
        return ApiResponse.ok(catalog.changeStock(principal.getAccountId(), id, input), RequestIdFilter.requestId(request));
    }
}
