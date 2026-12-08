package com.joylink.order.dto;

import com.fasterxml.jackson.annotation.JsonUnwrapped;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import com.joylink.order.entity.OrderItem;
import com.joylink.order.entity.RentalOrder;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

@Schema(requiredProperties = {"customerId", "recipientName", "phone", "addressText", "items", "games"})
public record OrderView(@JsonUnwrapped OrderSummary order,
        @Schema(type = "string", pattern = "^[0-9]+$")
        @JsonSerialize(using = ToStringSerializer.class) Long customerId,
        String recipientName, String phone, String addressText, List<OrderItemView> items, List<OrderGamePreview> games) {
    public static OrderView from(RentalOrder order, List<OrderItem> items, long overdueDays, List<OrderGamePreview> games) {
        return new OrderView(OrderSummary.from(order, overdueDays), order.getCustomerId(), order.getRecipientName(),
                order.getPhone(), order.getAddressText(), items.stream().map(OrderItemView::from).toList(), games);
    }
}
