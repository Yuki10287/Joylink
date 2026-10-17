package com.joylink.order.dto;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import com.joylink.order.entity.RentalOrder;
import com.joylink.order.enums.CancelReason;
import com.joylink.order.enums.OrderStatus;
import com.joylink.order.enums.PaymentResult;
import com.joylink.order.enums.RefundResult;
import com.joylink.order.enums.ReceiptSource;
import com.joylink.shared.web.json.MoneySerializer;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Schema(requiredProperties = {"id", "status", "rentalDays", "rentAmount", "depositAmount", "totalAmount",
        "createdAt", "paymentDueAt", "paymentResult", "paidAt", "cancelledAt", "cancelReason", "refundResult",
        "refundAmount", "refundedAt", "shippingTracking", "shippedAt", "autoReceiveAt", "receivedAt",
        "receiptSource", "returnDueAt", "returnTracking", "returnSubmittedAt", "completedAt", "overdueDays"})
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
        @Schema(type = "string", format = "local-date-time", description = "北京时间，无时区后缀", example = "2026-10-17T20:30:00")
        LocalDateTime createdAt,
        @Schema(type = "string", format = "local-date-time", description = "北京时间，无时区后缀", example = "2026-10-17T20:30:00")
        LocalDateTime paymentDueAt,
        @Schema(nullable = true) PaymentResult paymentResult,
        @Schema(nullable = true, type = "string", format = "local-date-time", description = "北京时间，无时区后缀")
        LocalDateTime paidAt,
        @Schema(nullable = true, type = "string", format = "local-date-time", description = "北京时间，无时区后缀")
        LocalDateTime cancelledAt,
        @Schema(nullable = true) CancelReason cancelReason,
        @Schema(nullable = true) RefundResult refundResult,
        @Schema(nullable = true, type = "string", example = "36.00")
        @JsonSerialize(using = MoneySerializer.class) BigDecimal refundAmount,
        @Schema(nullable = true, type = "string", format = "local-date-time", description = "北京时间，无时区后缀")
        LocalDateTime refundedAt,
        @Schema(types = {"string", "null"}) String shippingTracking,
        @Schema(nullable = true, type = "string", format = "local-date-time", description = "北京时间，无时区后缀")
        LocalDateTime shippedAt,
        @Schema(nullable = true, type = "string", format = "local-date-time", description = "北京时间，无时区后缀")
        LocalDateTime autoReceiveAt,
        @Schema(nullable = true, type = "string", format = "local-date-time", description = "北京时间，无时区后缀")
        LocalDateTime receivedAt,
        @Schema(nullable = true) ReceiptSource receiptSource,
        @Schema(nullable = true, type = "string", format = "local-date-time", description = "北京时间，无时区后缀")
        LocalDateTime returnDueAt,
        @Schema(types = {"string", "null"}) String returnTracking,
        @Schema(nullable = true, type = "string", format = "local-date-time", description = "北京时间，无时区后缀")
        LocalDateTime returnSubmittedAt,
        @Schema(nullable = true, type = "string", format = "local-date-time", description = "北京时间，无时区后缀")
        LocalDateTime completedAt,
        long overdueDays) {
    public static OrderSummary from(RentalOrder order, long overdueDays) {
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
                order.getRefundedAt(),
                order.getShippingTracking(), order.getShippedAt(), order.getAutoReceiveAt(),
                order.getReceivedAt(), order.getReceiptSource(), order.getReturnDueAt(),
                order.getReturnTracking(), order.getReturnSubmittedAt(), order.getCompletedAt(),
                overdueDays);
    }
}
