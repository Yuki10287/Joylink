package com.joylink.order.model;

import com.baomidou.mybatisplus.annotation.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

/** rental_order 主表记录。 */
@TableName(value = "rental_order", autoResultMap = true)
@Getter
@Setter
public class RentalOrder {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String orderNo;
    private Long userId;
    private OrderStatus status;
    private Integer rentalDays;
    private BigDecimal rentAmount;
    private BigDecimal depositAmount;
    private BigDecimal payableAmount;
    private LocalDateTime paidAt;
    private Integer version;
    private LocalDateTime createdAt;
    private String outboundCarrier;
    private String outboundTrackingNo;
    private LocalDateTime shippedAt;
    private LocalDateTime receivedAt;
    private LocalDateTime returnDueAt;
}
