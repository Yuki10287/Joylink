package com.joylink.order.dto;

import com.joylink.order.model.OperatorType;
import com.joylink.order.model.OrderStatus;
import java.time.LocalDateTime;

/** 订单状态变更记录；顾客侧不暴露内部操作用户 ID。 */
public record OrderStatusHistoryResponse(
        long id,
        OrderStatus fromStatus,
        OrderStatus toStatus,
        OperatorType operatorType,
        String reason,
        LocalDateTime createdAt) {
}
