package com.joylink.notification.model;

import java.time.LocalDateTime;

public record ShipmentEmail(long id, long orderId, String recipient, String subject,
        String status, int attemptCount, String lastError, LocalDateTime sentAt,
        String orderNo, String carrier, String trackingNo) {
}
