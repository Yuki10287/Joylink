package com.joylink.order.shipment.service;

import com.joylink.order.dto.OrderPage;
import com.joylink.order.dto.OrderResponse;
import com.joylink.order.model.OrderStatus;

/** Public business contract. */
public interface ShipmentService {
    com.joylink.notification.dto.EmailDeliveryResponse getEmail(long orderId);
    com.joylink.notification.dto.EmailDeliveryResponse sendEmail(long orderId);
    OrderPage list(OrderStatus status, int page, int size);
    OrderResponse get(long orderId);
    OrderResponse ship(long adminId, long orderId, String carrier, String trackingNo);
}
