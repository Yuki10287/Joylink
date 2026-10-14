package com.joylink.catalog.mapper.model;

import com.joylink.catalog.model.ShelfStatus;
import java.math.BigDecimal;
import lombok.Getter;
import lombok.Setter;

/**
 * 目录查询的数据库行模型，字段与 game、category、game_inventory 对应。
 *
 * AI 辅助：字段映射初稿经 Codex 协助整理，并按 schema.sql 复核。
 */
@Getter
@Setter
public class GameCatalogRow {

    private Long id;
    private Long categoryId;
    private String categoryName;
    private String name;
    private String description;
    private String coverUrl;
    private Integer minPlayers;
    private Integer maxPlayers;
    private BigDecimal dailyRent;
    private BigDecimal deposit;
    private ShelfStatus shelfStatus;
    private Integer totalQuantity;
    private Integer availableQuantity;
    private String languageCodes;

}
