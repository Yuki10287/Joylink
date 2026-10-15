package com.joylink.catalog.dto;

import com.joylink.catalog.entity.Game;

public record GameWithCategory(Game game, String categoryName) {
}
