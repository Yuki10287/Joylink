package com.joylink.order.dto;

import java.time.LocalDateTime;

public record ShipmentResponse(String carrier, String trackingNo, LocalDateTime shippedAt) {
}
