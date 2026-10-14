package com.joylink.notification.service;

import com.joylink.notification.dto.EmailDeliveryResponse;
import com.joylink.notification.model.ShipmentDetails;

public interface ShipmentEmailService {
    void queue(long orderId, String recipient, String subject);
    EmailDeliveryResponse get(long orderId);
    EmailDeliveryResponse send(long orderId, ShipmentDetails details);
}
