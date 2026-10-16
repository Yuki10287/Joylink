package com.joylink.catalog;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum CatalogPlayerRange {
    SINGLE(1, 1),
    ONE_TO_TWO(1, 2),
    ONE_TO_FOUR(1, 4),
    ONE_TO_EIGHT(1, 8),
    TWO(2, 2),
    TWO_TO_EIGHT(2, 8);

    private final int minPlayers;
    private final int maxPlayers;
}
