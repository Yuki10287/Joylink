package com.joylink.order.payment.model;

import com.baomidou.mybatisplus.annotation.*;
import java.math.BigDecimal;
import lombok.Getter;
import lombok.Setter;

/** payment_record 的 PAYMENT 行。 */
@TableName(value = "payment_record", autoResultMap = true)
@Getter
@Setter
public class PaymentRecord {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long orderId;
    private PaymentRecordType recordType;
    private PaymentStatus status;
    private BigDecimal amount;
    private String requestNo;
    private Integer attemptCount;
    private String failureReason;
}
