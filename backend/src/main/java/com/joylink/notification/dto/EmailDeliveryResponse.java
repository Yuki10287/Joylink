package com.joylink.notification.dto;

import java.time.LocalDateTime;
import com.joylink.notification.model.ShipmentEmail;

public record EmailDeliveryResponse(String status, int attemptCount, String lastError,
        LocalDateTime sentAt, boolean configured) {
    public static EmailDeliveryResponse from(ShipmentEmail email, boolean configured) {
        return new EmailDeliveryResponse(email.status(), email.attemptCount(), email.lastError(),
                email.sentAt(), configured);
    }
}
