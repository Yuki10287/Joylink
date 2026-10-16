package com.joylink.order.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.joylink.catalog.dto.RentalGameView;
import com.joylink.shared.web.json.MoneySerializer;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.List;

@Schema(requiredProperties = {"rentalDays", "items", "rentAmount", "depositAmount", "totalAmount"})
public record CartView(@Schema(types = {"integer", "null"}) Integer rentalDays, List<RentalGameView> items,
        @Schema(nullable = true, type = "string", example = "36.00")
        @JsonSerialize(using = MoneySerializer.class) BigDecimal rentAmount,
        @Schema(type = "string", example = "36.00")
        @JsonSerialize(using = MoneySerializer.class) BigDecimal depositAmount,
        @Schema(nullable = true, type = "string", example = "36.00")
        @JsonSerialize(using = MoneySerializer.class) BigDecimal totalAmount) {
    public static CartView from(Integer rentalDays, List<RentalGameView> games) {
        var deposit = games.stream().map(RentalGameView::deposit).reduce(BigDecimal.ZERO, BigDecimal::add);
        var rent = rentalDays == null ? null : games.stream().map(RentalGameView::dailyRent)
                .reduce(BigDecimal.ZERO, BigDecimal::add).multiply(BigDecimal.valueOf(rentalDays));
        return new CartView(rentalDays, games, rent, deposit, rent == null ? null : rent.add(deposit));
    }
}
