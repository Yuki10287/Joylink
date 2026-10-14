package com.joylink.catalog.controller;

import com.joylink.catalog.dto.GameCatalogItem;
import com.joylink.catalog.dto.GameCatalogPage;
import com.joylink.catalog.model.CatalogQuery;
import com.joylink.catalog.service.GameCatalogService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 公开游戏目录接口。
 *
 * AI 辅助：接口骨架经 Codex 协助整理，URL 和参数作为项目约定由项目使用者确认。
 */
@RestController
@RequestMapping("/api/catalog/games")
@RequiredArgsConstructor
public class GameCatalogController {

    private final GameCatalogService service;

    @GetMapping
    public GameCatalogPage list(
            @RequestParam(defaultValue = "1") Integer page,
            @RequestParam(defaultValue = "12") Integer size,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) String languageCode,
            @RequestParam(required = false) Integer players,
            @RequestParam(defaultValue = "false") Boolean availableOnly) {
        CatalogQuery query = new CatalogQuery(
                page, size, keyword, categoryId, languageCode, players, availableOnly);
        return service.list(query);
    }

    @GetMapping("/{id}")
    public ResponseEntity<GameCatalogItem> detail(@PathVariable long id) {
        return service.findById(id)
                .map(ResponseEntity::ok)
                .orElseThrow(com.joylink.catalog.exception.GameNotFoundException::new);
    }
}
