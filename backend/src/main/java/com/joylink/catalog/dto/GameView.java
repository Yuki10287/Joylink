package com.joylink.catalog.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import com.joylink.catalog.entity.Game;
import com.joylink.shared.web.json.MoneySerializer;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.List;

@Schema(requiredProperties = {"id", "categoryId", "categoryName", "name", "coverUrl", "thumbnailUrl", "description", "languages", "minPlayers", "maxPlayers",
        "dailyRent", "deposit", "totalStock", "occupiedStock", "availableStock", "published"})
public record GameView(
        @Schema(type = "string", pattern = "^[0-9]+$")
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        @Schema(type = "string", pattern = "^[0-9]+$")
        @JsonSerialize(using = ToStringSerializer.class) Long categoryId,
        String categoryName, String name, String coverUrl,
        @Schema(description = "网页缩略图地址；无缩略图时返回原封面地址") String thumbnailUrl, String description, List<String> languages, int minPlayers, int maxPlayers,
        @Schema(type = "string", example = "2.50")
        @JsonSerialize(using = MoneySerializer.class) BigDecimal dailyRent,
        @Schema(type = "string", example = "80.00")
        @JsonSerialize(using = MoneySerializer.class) BigDecimal deposit,
        int totalStock, int occupiedStock, int availableStock, boolean published) {
    public static GameView from(Game game, String categoryName, String thumbnailUrl) {
        return new GameView(game.getId(), game.getCategoryId(), categoryName, game.getName(),
                game.getCoverUrl(), thumbnailUrl, game.getDescription(),
                List.copyOf(game.getLanguages()), game.getMinPlayers(), game.getMaxPlayers(),
                game.getDailyRent(), game.getDeposit(), game.getTotalStock(), game.getOccupiedStock(),
                game.getTotalStock() - game.getOccupiedStock(), game.getPublished());
    }
}
