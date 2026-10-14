package com.joylink.notification.model;

import java.time.LocalDateTime;

public record ShipmentEmail(long id, long orderId, String recipient, String subject,
        EmailStatus status, int attemptCount, EmailError lastError, LocalDateTime sentAt) {
}
