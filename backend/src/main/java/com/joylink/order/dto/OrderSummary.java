package com.joylink.order.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import com.joylink.order.entity.RentalOrder;
import com.joylink.order.enums.CancelReason;
import com.joylink.order.enums.OrderStatus;
import com.joylink.order.enums.PaymentResult;
import com.joylink.order.enums.RefundResult;
import com.joylink.shared.web.json.MoneySerializer;
import com.joylink.shared.web.json.UtcDateTimeSerializer;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.LocalDateTime;

public record OrderSummary(
        @Schema(type = "string", pattern = "^[0-9]+$")
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        OrderStatus status,
        Integer rentalDays,
        @Schema(type = "string", example = "36.00")
        @JsonSerialize(using = MoneySerializer.class) BigDecimal rentAmount,
        @Schema(type = "string", example = "36.00")
        @JsonSerialize(using = MoneySerializer.class) BigDecimal depositAmount,
        @Schema(type = "string", example = "36.00")
        @JsonSerialize(using = MoneySerializer.class) BigDecimal totalAmount,
        @Schema(type = "string", format = "date-time")
        @JsonSerialize(using = UtcDateTimeSerializer.class) LocalDateTime createdAt,
        @Schema(type = "string", format = "date-time")
        @JsonSerialize(using = UtcDateTimeSerializer.class) LocalDateTime paymentDueAt,
        PaymentResult paymentResult,
        @Schema(type = "string", format = "date-time")
        @JsonSerialize(using = UtcDateTimeSerializer.class) LocalDateTime paidAt,
        @Schema(type = "string", format = "date-time")
        @JsonSerialize(using = UtcDateTimeSerializer.class) LocalDateTime cancelledAt,
        CancelReason cancelReason,
        RefundResult refundResult,
        @Schema(type = "string", example = "36.00")
        @JsonSerialize(using = MoneySerializer.class) BigDecimal refundAmount,
        @Schema(type = "string", format = "date-time")
        @JsonSerialize(using = UtcDateTimeSerializer.class) LocalDateTime refundedAt) {
    public static OrderSummary from(RentalOrder order) {
        return new OrderSummary(
                order.getId(),
                order.getStatus(),
                order.getRentalDays(),
                order.getRentAmount(),
                order.getDepositAmount(),
                order.getRentAmount().add(order.getDepositAmount()),
                order.getCreatedAt(),
                order.getPaymentDueAt(),
                order.getPaymentResult(),
                order.getPaidAt(),
                order.getCancelledAt(),
                order.getCancelReason(),
                order.getRefundResult(),
                order.getRefundAmount(),
                order.getRefundedAt());
    }
}
