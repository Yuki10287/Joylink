package com.joylink.order.payment.service.impl;

import com.joylink.catalog.service.InventoryService;
import com.joylink.order.model.OrderItemSnapshot;
import com.joylink.order.model.OrderStatus;
import com.joylink.order.model.RentalOrder;
import com.joylink.order.payment.dto.PaymentResponse;
import com.joylink.order.payment.exception.PaymentOrderNotFoundException;
import com.joylink.order.payment.exception.PaymentOrderStateException;
import com.joylink.order.payment.exception.PaymentRequestConflictException;
import com.joylink.order.payment.mapper.PaymentMapper;
import com.joylink.order.payment.model.PaymentRecord;
import com.joylink.order.payment.model.PaymentRecordType;
import com.joylink.order.payment.model.PaymentStatus;
import com.joylink.order.payment.service.PaymentResult;
import com.joylink.order.payment.service.PaymentService;
import com.joylink.shared.error.ErrorCode;
import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 本地模拟支付：锁订单与库存，在一个事务中完成扣库存和状态流转。 */
@Service
public class PaymentServiceImpl implements PaymentService {

    private static final String STOCK_MESSAGE = "卡带可用库存不足，支付未完成";
    private static final String PAYMENT_REASON = "顾客完成模拟支付";

    private final PaymentMapper mapper;
    private final InventoryService inventory;

    public PaymentServiceImpl(PaymentMapper mapper, InventoryService inventory) {
        this.mapper = mapper;
        this.inventory = inventory;
    }

    @Transactional(readOnly = true)
    public String requestNo(long userId, long orderId) {
        String requestNo = mapper.findRequestNoForOwner(orderId, userId);
        if (requestNo == null) {
            throw new PaymentOrderNotFoundException();
        }
        return requestNo;
    }

    @Transactional
    public PaymentResult pay(long userId, long orderId, String requestNo) {
        if (userId <= 0 || orderId <= 0) {
            throw new PaymentOrderNotFoundException();
        }
        String normalizedRequestNo = normalizeRequestNo(requestNo);
        if (normalizedRequestNo == null) {
            throw new IllegalArgumentException("requestNo must not be blank");
        }

        // 订单锁串行化同一订单的支付。支付记录用普通读取，避免未存在记录的间隙锁互锁；
        // 跨订单的请求号竞争由唯一键约束处理。
        RentalOrder order = mapper.findOrderByIdAndUserIdForUpdate(orderId, userId);
        if (order == null) {
            throw new PaymentOrderNotFoundException();
        }

        PaymentRecord payment = mapper.findPaymentForOrder(orderId);
        if (payment != null) {
            if (!normalizedRequestNo.equals(payment.getRequestNo())) {
                throw new PaymentRequestConflictException();
            }
            if (PaymentStatus.SUCCESS.equals(payment.getStatus())) {
                return PaymentResult.success(response(order, payment, PaymentStatus.SUCCESS, order.getStatus()));
            }
        } else {
            PaymentRecord requestRecord = mapper.findPaymentByRequestNo(normalizedRequestNo);
            if (requestRecord != null) {
                throw new PaymentRequestConflictException();
            }
            payment = new PaymentRecord();
            payment.setOrderId(orderId);
            payment.setRecordType(PaymentRecordType.PAYMENT);
            payment.setStatus(PaymentStatus.PENDING);
            payment.setAmount(money(order.getPayableAmount()));
            payment.setRequestNo(normalizedRequestNo);
            try {
                mapper.insertPayment(payment);
            } catch (DuplicateKeyException exception) {
                // 处理两个不同订单同时使用同一请求号的唯一键竞争。
                throw new PaymentRequestConflictException();
            }
        }

        if (!OrderStatus.PENDING_PAYMENT.equals(order.getStatus())) {
            throw new PaymentOrderStateException();
        }

        List<OrderItemSnapshot> items = mapper.findOrderItemsForPayment(orderId);
        List<Long> gameIds = items == null ? List.of() : items.stream()
                .map(OrderItemSnapshot::getGameId)
                .filter(id -> id != null)
                .distinct()
                .sorted(Comparator.naturalOrder())
                .toList();
        if (gameIds.isEmpty()) {
            return fail(payment, order, "订单没有可支付的卡带条目");
        }

        if (!inventory.occupyForPayment(gameIds)) {
            return fail(payment, order, STOCK_MESSAGE);
        }
        if (mapper.markOrderPaid(orderId, userId) != 1) {
            throw new IllegalStateException("order status changed during payment");
        }
        if (mapper.markPaymentSuccess(payment.getId()) != 1) {
            throw new IllegalStateException("payment record could not be completed");
        }
        mapper.insertPaymentStatusHistory(orderId, userId, PAYMENT_REASON);

        order.setStatus(OrderStatus.PENDING_SHIPMENT);
        return PaymentResult.success(response(order, payment, PaymentStatus.SUCCESS, OrderStatus.PENDING_SHIPMENT));
    }

    private PaymentResult fail(PaymentRecord payment, RentalOrder order, String reason) {
        int attemptCount = nextAttemptCount(payment);
        if (mapper.markPaymentFailed(payment.getId(), attemptCount, reason) != 1) {
            throw new IllegalStateException("payment failure could not be recorded");
        }
        payment.setStatus(PaymentStatus.FAILED);
        payment.setAttemptCount(attemptCount);
        payment.setFailureReason(reason);
        return PaymentResult.failure(response(order, payment, PaymentStatus.FAILED, OrderStatus.PENDING_PAYMENT),
                ErrorCode.INSUFFICIENT_STOCK, reason);
    }

    private int nextAttemptCount(PaymentRecord payment) {
        int current = payment.getAttemptCount() == null ? 0 : payment.getAttemptCount();
        return Math.max(1, current + (PaymentStatus.FAILED.equals(payment.getStatus()) ? 1 : 0));
    }

    private PaymentResponse response(RentalOrder order, PaymentRecord payment,
            PaymentStatus paymentStatus, OrderStatus orderStatus) {
        BigDecimal amount = payment.getAmount() == null
                ? money(order.getPayableAmount()) : money(payment.getAmount());
        return new PaymentResponse(order.getId(), order.getOrderNo(), payment.getRequestNo(),
                paymentStatus, orderStatus, amount);
    }

    private String normalizeRequestNo(String requestNo) {
        if (requestNo == null) {
            return null;
        }
        String value = requestNo.trim();
        return value.isEmpty() || value.length() > 64 ? null : value;
    }

    private BigDecimal money(BigDecimal value) {
        return value == null ? BigDecimal.ZERO.setScale(2) : value.setScale(2);
    }
}
