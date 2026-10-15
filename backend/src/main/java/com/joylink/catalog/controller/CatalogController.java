package com.joylink.catalog.controller;

import com.joylink.catalog.dto.CategoryView;
import com.joylink.catalog.dto.GameQuery;
import com.joylink.catalog.dto.GameView;
import com.joylink.catalog.service.CatalogService;
import com.joylink.shared.web.RequestIdFilter;
import com.joylink.shared.web.response.ApiResponse;
import com.joylink.shared.web.response.PageResult;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class CatalogController {
    private final CatalogService catalog;

    @GetMapping("/categories")
    public ApiResponse<List<CategoryView>> categories(HttpServletRequest request) {
        return ApiResponse.ok(catalog.listCategories(true), RequestIdFilter.requestId(request));
    }

    @GetMapping("/games")
    public ApiResponse<PageResult<GameView>> games(@Valid @ModelAttribute GameQuery query, HttpServletRequest request) {
        return ApiResponse.ok(catalog.listGames(query, true), RequestIdFilter.requestId(request));
    }

    @GetMapping("/games/{id}")
    public ApiResponse<GameView> game(@PathVariable long id, HttpServletRequest request) {
        return ApiResponse.ok(catalog.getGame(id, true), RequestIdFilter.requestId(request));
    }
}
