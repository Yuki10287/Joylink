package com.joylink.order.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import com.joylink.order.entity.CheckoutRequestContent;
import com.joylink.shared.error.BusinessException;
import com.joylink.shared.error.ErrorCode;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.util.List;

public record CheckoutRequest(
        @ArraySchema(uniqueItems = true, schema = @Schema(implementation = String.class, pattern = "^[0-9]+$"))
        @JsonSerialize(contentUsing = ToStringSerializer.class)
        @NotEmpty(message = "请选择游戏")
        List<@NotNull(message = "游戏编号不能为空") @Positive(message = "游戏编号必须为正整数") Long> gameIds,
        @NotNull(message = "请选择租期") @Min(value = 3, message = "租期至少为 3 天")
        @Max(value = 30, message = "租期最多为 30 天") Integer rentalDays,
        @Schema(type = "string", pattern = "^[0-9]+$")
        @JsonSerialize(using = ToStringSerializer.class)
        @NotNull(message = "请选择收货地址") @Positive(message = "地址编号必须为正整数") Long addressId) {
    public CheckoutRequestContent normalized() {
        var ids = gameIds.stream().distinct().sorted().toList();
        if (ids.size() != gameIds.size()) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST, "同款游戏不能重复");
        }
        return new CheckoutRequestContent(ids, rentalDays, addressId);
    }

    public static CheckoutRequest from(CheckoutRequestContent content) {
        return new CheckoutRequest(content.gameIds(), content.rentalDays(), content.addressId());
    }
}
