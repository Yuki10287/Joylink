package com.joylink.order.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.joylink.order.enums.CancelReason;
import com.joylink.order.enums.OrderStatus;
import com.joylink.order.enums.PaymentResult;
import com.joylink.order.enums.ReceiptSource;
import com.joylink.order.enums.RefundResult;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

/** rental_order 表映射；DATETIME 字段按 UTC 解释，业务规则由所属模块服务校验。 */
@Getter
@Setter
@TableName(value = "rental_order", autoResultMap = true)
public class RentalOrder {
    @TableId(type = IdType.AUTO)
    private Long id;

    private Long customerId;

    private Long confirmationId;

    private OrderStatus status;

    private Integer rentalDays;

    private BigDecimal rentAmount;

    private BigDecimal depositAmount;

    private String recipientName;

    private String phone;

    private String addressText;

    private LocalDateTime createdAt;

    private LocalDateTime paymentDueAt;

    private PaymentResult paymentResult;

    private LocalDateTime paidAt;

    private LocalDateTime cancelledAt;

    private CancelReason cancelReason;

    private RefundResult refundResult;

    private BigDecimal refundAmount;

    private LocalDateTime refundedAt;

    private String shippingTracking;

    private LocalDateTime shippedAt;

    private LocalDateTime autoReceiveAt;

    private LocalDateTime receivedAt;

    private ReceiptSource receiptSource;

    private LocalDateTime returnDueAt;

    private String returnTracking;

    private LocalDateTime returnSubmittedAt;

    private LocalDateTime completedAt;
}
