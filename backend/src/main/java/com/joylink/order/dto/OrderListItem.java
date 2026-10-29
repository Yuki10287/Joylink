package com.joylink.order.dto;

import com.fasterxml.jackson.annotation.JsonUnwrapped;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

@Schema(requiredProperties = {"games"})
public record OrderListItem(@JsonUnwrapped OrderSummary order, List<OrderGamePreview> games) {}
