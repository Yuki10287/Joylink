package com.joylink.order.model;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** rental_order 主表记录。 */
public class RentalOrder {

    private Long id;
    private String orderNo;
    private Long userId;
    private String status;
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

    public LocalDateTime getReceivedAt() { return receivedAt; }
    public void setReceivedAt(LocalDateTime receivedAt) { this.receivedAt = receivedAt; }
    public LocalDateTime getReturnDueAt() { return returnDueAt; }
    public void setReturnDueAt(LocalDateTime returnDueAt) { this.returnDueAt = returnDueAt; }

    public String getOutboundCarrier() { return outboundCarrier; }
    public void setOutboundCarrier(String outboundCarrier) { this.outboundCarrier = outboundCarrier; }
    public String getOutboundTrackingNo() { return outboundTrackingNo; }
    public void setOutboundTrackingNo(String outboundTrackingNo) { this.outboundTrackingNo = outboundTrackingNo; }
    public LocalDateTime getShippedAt() { return shippedAt; }
    public void setShippedAt(LocalDateTime shippedAt) { this.shippedAt = shippedAt; }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getOrderNo() { return orderNo; }
    public void setOrderNo(String orderNo) { this.orderNo = orderNo; }
    public Long getUserId() { return userId; }
    public void setUserId(Long userId) { this.userId = userId; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public Integer getRentalDays() { return rentalDays; }
    public void setRentalDays(Integer rentalDays) { this.rentalDays = rentalDays; }
    public BigDecimal getRentAmount() { return rentAmount; }
    public void setRentAmount(BigDecimal rentAmount) { this.rentAmount = rentAmount; }
    public BigDecimal getDepositAmount() { return depositAmount; }
    public void setDepositAmount(BigDecimal depositAmount) { this.depositAmount = depositAmount; }
    public BigDecimal getPayableAmount() { return payableAmount; }
    public void setPayableAmount(BigDecimal payableAmount) { this.payableAmount = payableAmount; }
    public LocalDateTime getPaidAt() { return paidAt; }
    public void setPaidAt(LocalDateTime paidAt) { this.paidAt = paidAt; }
    public Integer getVersion() { return version; }
    public void setVersion(Integer version) { this.version = version; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
