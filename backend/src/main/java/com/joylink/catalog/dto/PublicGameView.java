package com.joylink.catalog.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import com.joylink.shared.web.json.MoneySerializer;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.List;

@Schema(requiredProperties = {"id", "categoryId", "categoryName", "name", "coverUrl", "thumbnailUrl", "description", "languages", "minPlayers", "maxPlayers",
        "dailyRent", "deposit", "availableStock", "published"})
public record PublicGameView(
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
        int availableStock, boolean published) {
    public static PublicGameView from(GameView game) {
        return new PublicGameView(game.id(), game.categoryId(), game.categoryName(), game.name(),
                game.coverUrl(), game.thumbnailUrl(), game.description(),
                game.languages(), game.minPlayers(), game.maxPlayers(), game.dailyRent(), game.deposit(),
                game.availableStock(), game.published());
    }
}
