package com.joylink.order.payment.model;

import com.baomidou.mybatisplus.annotation.*;
import java.math.BigDecimal;

/** payment_record 的 PAYMENT 行。 */
@TableName(value = "payment_record", autoResultMap = true)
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

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getOrderId() { return orderId; }
    public void setOrderId(Long orderId) { this.orderId = orderId; }
    public PaymentRecordType getRecordType() { return recordType; }
    public void setRecordType(PaymentRecordType recordType) { this.recordType = recordType; }
    public PaymentStatus getStatus() { return status; }
    public void setStatus(PaymentStatus status) { this.status = status; }
    public BigDecimal getAmount() { return amount; }
    public void setAmount(BigDecimal amount) { this.amount = amount; }
    public String getRequestNo() { return requestNo; }
    public void setRequestNo(String requestNo) { this.requestNo = requestNo; }
    public Integer getAttemptCount() { return attemptCount; }
    public void setAttemptCount(Integer attemptCount) { this.attemptCount = attemptCount; }
    public String getFailureReason() { return failureReason; }
    public void setFailureReason(String failureReason) { this.failureReason = failureReason; }
}
