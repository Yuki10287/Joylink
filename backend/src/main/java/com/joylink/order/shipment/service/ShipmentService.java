package com.joylink.order.shipment.service;

import java.util.Set;
import com.joylink.order.dto.OrderPage;
import com.joylink.order.dto.OrderResponse;
import com.joylink.order.dto.OrderSummary;
import com.joylink.order.exception.InvalidOrderRequestException;
import com.joylink.order.exception.OrderNotFoundException;
import com.joylink.order.model.RentalOrder;
import com.joylink.order.service.RentalOrderService;
import com.joylink.order.shipment.exception.ShipmentStateException;
import com.joylink.order.shipment.mapper.ShipmentMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 管理员发货事务：物流、状态历史、操作记录和待发送邮件一起提交。 */
@Service
public class ShipmentService {
    private static final Set<String> STATUSES = Set.of("PENDING_PAYMENT", "PENDING_SHIPMENT",
            "SHIPPED", "RENTING", "RETURN_REQUESTED", "COMPLETED", "CANCELLED");
    private final ShipmentMapper mapper;
    private final RentalOrderService orders;

    public ShipmentService(ShipmentMapper mapper, RentalOrderService orders) {
        this.mapper = mapper;
        this.orders = orders;
    }

    @Transactional(readOnly = true)
    public OrderPage list(String status, int page, int size) {
        if (page < 1 || size < 1 || size > 50 || (status != null && !STATUSES.contains(status))) {
            throw new InvalidOrderRequestException();
        }
        return new OrderPage(mapper.list(status, ((long) page - 1) * size, size).stream()
                .map(OrderSummary::from).toList(), mapper.count(status), page, size);
    }

    @Transactional(readOnly = true)
    public OrderResponse get(long orderId) {
        RentalOrder order = requireOrder(mapper.find(orderId));
        return orders.getById(order.getUserId(), orderId);
    }

    @Transactional
    public OrderResponse ship(long adminId, long orderId, String carrier, String trackingNo) {
        String normalizedCarrier = normalize(carrier, 80);
        String normalizedTrackingNo = normalize(trackingNo, 100);
        RentalOrder order = requireOrder(mapper.lock(orderId));
        // 相同物流的重复点击返回现有结果；不改发货时间，不重复写邮件或操作记录。
        if ("SHIPPED".equals(order.getStatus())
                && normalizedCarrier.equals(order.getOutboundCarrier())
                && normalizedTrackingNo.equals(order.getOutboundTrackingNo())) {
            return orders.getById(order.getUserId(), orderId);
        }
        if (!"PENDING_SHIPMENT".equals(order.getStatus())) {
            throw new ShipmentStateException();
        }
        requireWrite(mapper.ship(orderId, normalizedCarrier, normalizedTrackingNo));
        requireWrite(mapper.insertHistory(orderId, adminId));
        requireWrite(mapper.insertAudit(orderId, adminId, normalizedCarrier, normalizedTrackingNo));
        // 这里只入库，不把“待发送”伪装成 SMTP 发送成功。
        requireWrite(mapper.queueEmail(orderId));
        return orders.getById(order.getUserId(), orderId);
    }

    private RentalOrder requireOrder(RentalOrder order) {
        if (order == null) throw new OrderNotFoundException();
        return order;
    }

    private String normalize(String value, int maxLength) {
        if (value == null || value.isBlank() || value.length() > maxLength
                || value.codePoints().anyMatch(Character::isISOControl)) {
            throw new InvalidOrderRequestException();
        }
        return value.strip();
    }

    private void requireWrite(int affected) {
        if (affected != 1) throw new IllegalStateException("Shipment transaction write count mismatch");
    }
}
