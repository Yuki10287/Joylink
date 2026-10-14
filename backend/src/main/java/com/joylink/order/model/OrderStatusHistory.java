package com.joylink.order.model;

import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

/** order_status_history 查询投影。 */
@Getter
@Setter
public class OrderStatusHistory {

    private Long id;
    private OrderStatus fromStatus;
    private OrderStatus toStatus;
    private OperatorType operatorType;
    private String reason;
    private LocalDateTime createdAt;
}
