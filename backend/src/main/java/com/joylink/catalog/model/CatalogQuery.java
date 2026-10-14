package com.joylink.catalog.model;

import lombok.Getter;

/**
 * 目录查询的规范化参数。页码从 1 开始，单页最多 50 条。
 *
 * AI 辅助：参数边界经 Codex 协助整理，并由项目使用者确认。
 */
@Getter
public final class CatalogQuery {

    public static final int DEFAULT_PAGE = 1;
    public static final int DEFAULT_SIZE = 12;
    public static final int MAX_SIZE = 50;

    private final int page;
    private final int size;
    private final long offset;
    private final String keyword;
    private final Long categoryId;
    private final String languageCode;
    private final Integer players;
    private final boolean availableOnly;

    public CatalogQuery(Integer page, Integer size, String keyword, Long categoryId,
            String languageCode, Integer players, Boolean availableOnly) {
        this.page = normalizePage(page);
        this.size = normalizeSize(size);
        this.offset = (long) (this.page - 1) * this.size;
        this.keyword = normalizeText(keyword);
        this.categoryId = categoryId;
        this.languageCode = normalizeText(languageCode);
        this.players = players;
        this.availableOnly = Boolean.TRUE.equals(availableOnly);
    }

    public static CatalogQuery defaults() {
        return new CatalogQuery(DEFAULT_PAGE, DEFAULT_SIZE, null, null, null, null, false);
    }

    private static int normalizePage(Integer value) {
        return value == null || value < 1 ? DEFAULT_PAGE : value;
    }

    private static int normalizeSize(Integer value) {
        if (value == null) {
            return DEFAULT_SIZE;
        }
        return Math.min(Math.max(value, 1), MAX_SIZE);
    }

    private static String normalizeText(String value) {
        if (value == null) {
            return null;
        }
        String normalized = value.trim();
        return normalized.isEmpty() ? null : normalized;
    }

}
