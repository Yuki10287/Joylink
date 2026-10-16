package com.joylink.catalog.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import com.joylink.shared.web.json.MoneySerializer;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;

@Schema(requiredProperties = {"id", "name", "coverUrl", "dailyRent", "deposit", "availableStock", "rentable"})
public record RentalGameView(
        @Schema(type = "string", pattern = "^[0-9]+$")
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        String name,
        String coverUrl,
        @Schema(type = "string", example = "36.00")
        @JsonSerialize(using = MoneySerializer.class) BigDecimal dailyRent,
        @Schema(type = "string", example = "36.00")
        @JsonSerialize(using = MoneySerializer.class) BigDecimal deposit,
        int availableStock, boolean rentable) {
}
