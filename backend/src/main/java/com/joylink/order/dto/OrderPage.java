package com.joylink.order.dto;

import java.util.List;

public record OrderPage(List<OrderSummary> items, long total, int page, int size) {
}
