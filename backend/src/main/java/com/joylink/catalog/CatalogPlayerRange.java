package com.joylink.catalog;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum CatalogPlayerRange {
    SINGLE("[1]"),
    ONE_TO_TWO("[1,2]"),
    ONE_TO_FOUR("[1,2,3,4]"),
    ONE_TO_EIGHT("[1,2,3,4,5,6,7,8]");

    private final String playerCountsJson;
}
