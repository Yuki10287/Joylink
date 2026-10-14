package com.joylink.notification.dto;

import com.joylink.notification.model.EmailError;
import com.joylink.notification.model.EmailStatus;
import com.joylink.notification.model.ShipmentEmail;
import java.time.LocalDateTime;

public record EmailDeliveryResponse(EmailStatus status, int attemptCount, EmailError lastError,
        LocalDateTime sentAt, boolean configured) {
    public static EmailDeliveryResponse from(ShipmentEmail email, boolean configured) {
        return new EmailDeliveryResponse(email.status(), email.attemptCount(), email.lastError(),
                email.sentAt(), configured);
    }
}
