package com.joylink.catalog.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import com.joylink.catalog.entity.Game;
import com.joylink.shared.web.json.MoneySerializer;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.List;

@Schema(requiredProperties = {"id", "categoryId", "categoryName", "name", "coverUrl", "description", "languages", "playerCounts",
        "dailyRent", "deposit", "totalStock", "occupiedStock", "availableStock", "published"})
public record GameView(
        @Schema(type = "string", pattern = "^[0-9]+$")
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        @Schema(type = "string", pattern = "^[0-9]+$")
        @JsonSerialize(using = ToStringSerializer.class) Long categoryId,
        String categoryName, String name, String coverUrl, String description, List<String> languages, List<Integer> playerCounts,
        @Schema(type = "string", example = "2.50")
        @JsonSerialize(using = MoneySerializer.class) BigDecimal dailyRent,
        @Schema(type = "string", example = "80.00")
        @JsonSerialize(using = MoneySerializer.class) BigDecimal deposit,
        int totalStock, int occupiedStock, int availableStock, boolean published) {
    public static GameView from(Game game, String categoryName) {
        return new GameView(game.getId(), game.getCategoryId(), categoryName, game.getName(),
                game.getCoverUrl(), game.getDescription(),
                List.copyOf(game.getLanguages()), List.copyOf(game.getPlayerCounts()),
                game.getDailyRent(), game.getDeposit(), game.getTotalStock(), game.getOccupiedStock(),
                game.getTotalStock() - game.getOccupiedStock(), game.getPublished());
    }
}
