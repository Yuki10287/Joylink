package com.joylink.catalog.service.impl;

import com.joylink.catalog.dto.GameCatalogItem;
import com.joylink.catalog.dto.GameCatalogPage;
import com.joylink.catalog.mapper.GameCatalogMapper;
import com.joylink.catalog.mapper.model.GameCatalogRow;
import com.joylink.catalog.model.CatalogQuery;
import com.joylink.catalog.service.GameCatalogService;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * 公开目录查询服务，只读取上架且未软删除的游戏。
 *
 * AI 辅助：转换和分页边界经 Codex 协助整理，行为由项目使用者测试确认。
 */
@Service
@RequiredArgsConstructor
public class GameCatalogServiceImpl implements GameCatalogService {

    private final GameCatalogMapper mapper;

    public GameCatalogPage list(CatalogQuery query) {
        CatalogQuery effectiveQuery = query == null ? CatalogQuery.defaults() : query;
        long total = mapper.countGames(effectiveQuery);
        List<GameCatalogRow> rows = mapper.findGames(effectiveQuery);
        List<GameCatalogItem> items = rows == null
                ? List.of()
                : rows.stream().map(this::toItem).toList();
        return new GameCatalogPage(effectiveQuery.getPage(), effectiveQuery.getSize(), total, items);
    }

    public Optional<GameCatalogItem> findById(long id) {
        if (id <= 0) {
            return Optional.empty();
        }
        return Optional.ofNullable(mapper.findGameById(id)).map(this::toItem);
    }

    private GameCatalogItem toItem(GameCatalogRow row) {
        return new GameCatalogItem(
                row.getId(),
                row.getCategoryId(),
                row.getCategoryName(),
                row.getName(),
                row.getDescription(),
                row.getCoverUrl(),
                row.getMinPlayers(),
                row.getMaxPlayers(),
                row.getDailyRent(),
                row.getDeposit(),
                defaultQuantity(row.getTotalQuantity()),
                defaultQuantity(row.getAvailableQuantity()),
                parseLanguages(row.getLanguageCodes()));
    }

    private Integer defaultQuantity(Integer quantity) {
        return quantity == null ? 0 : quantity;
    }

    private List<String> parseLanguages(String languageCodes) {
        if (languageCodes == null || languageCodes.isBlank()) {
            return List.of();
        }
        return Collections.unmodifiableList(Arrays.stream(languageCodes.split(","))
                .map(String::trim)
                .filter(value -> !value.isEmpty())
                .toList());
    }
}
