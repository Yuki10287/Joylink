package com.joylink.order.payment.service;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.joylink.order.model.OrderItemSnapshot;
import com.joylink.order.model.RentalOrder;
import com.joylink.order.payment.dto.PaymentResponse;
import com.joylink.order.payment.exception.PaymentOrderNotFoundException;
import com.joylink.order.payment.exception.PaymentOrderStateException;
import com.joylink.order.payment.exception.PaymentRequestConflictException;
import com.joylink.order.payment.mapper.PaymentMapper;
import com.joylink.order.payment.mapper.model.PaymentInventoryRow;
import com.joylink.order.payment.model.PaymentRecord;

/** 本地模拟支付：锁订单与库存，在一个事务中完成扣库存和状态流转。 */
@Service
public class PaymentService {

    private static final String PENDING_PAYMENT = "PENDING_PAYMENT";
    private static final String PENDING_SHIPMENT = "PENDING_SHIPMENT";
    private static final String SUCCESS = "SUCCESS";
    private static final String FAILED = "FAILED";
    private static final String PAYMENT_RECORD = "PAYMENT";
    private static final String INSUFFICIENT_STOCK = "INSUFFICIENT_STOCK";
    private static final String STOCK_MESSAGE = "卡带可用库存不足，支付未完成";
    private static final String PAYMENT_REASON = "顾客完成模拟支付";

    private final PaymentMapper mapper;

    public PaymentService(PaymentMapper mapper) {
        this.mapper = mapper;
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
            if (SUCCESS.equals(payment.getStatus())) {
                return PaymentResult.success(response(order, payment, SUCCESS, order.getStatus()));
            }
        } else {
            PaymentRecord requestRecord = mapper.findPaymentByRequestNo(normalizedRequestNo);
            if (requestRecord != null) {
                throw new PaymentRequestConflictException();
            }
            payment = new PaymentRecord();
            payment.setOrderId(orderId);
            payment.setRecordType(PAYMENT_RECORD);
            payment.setStatus("PENDING");
            payment.setAmount(money(order.getPayableAmount()));
            payment.setRequestNo(normalizedRequestNo);
            try {
                mapper.insertPayment(payment);
            } catch (DuplicateKeyException exception) {
                // 处理两个不同订单同时使用同一请求号的唯一键竞争。
                throw new PaymentRequestConflictException();
            }
        }

        if (!PENDING_PAYMENT.equals(order.getStatus())) {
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

        List<PaymentInventoryRow> inventoryRows = mapper.findInventoryForUpdate(gameIds);
        Map<Long, PaymentInventoryRow> inventoryByGame = new LinkedHashMap<>();
        if (inventoryRows != null) {
            inventoryRows.stream().sorted(Comparator.comparing(PaymentInventoryRow::getGameId))
                    .forEach(row -> inventoryByGame.put(row.getGameId(), row));
        }
        for (Long gameId : gameIds) {
            PaymentInventoryRow row = inventoryByGame.get(gameId);
            if (row == null || row.getAvailableQuantity() == null || row.getAvailableQuantity() <= 0) {
                return fail(payment, order, STOCK_MESSAGE);
            }
        }

        // 库存行按 game_id 升序锁定；锁已持有后再做条件扣减，避免超卖。
        for (Long gameId : gameIds) {
            if (mapper.decrementInventory(gameId) != 1) {
                throw new IllegalStateException("inventory changed during payment");
            }
        }
        if (mapper.markOrderPaid(orderId, userId) != 1) {
            throw new IllegalStateException("order status changed during payment");
        }
        if (mapper.markPaymentSuccess(payment.getId()) != 1) {
            throw new IllegalStateException("payment record could not be completed");
        }
        mapper.insertPaymentStatusHistory(orderId, userId, PAYMENT_REASON);

        order.setStatus(PENDING_SHIPMENT);
        return PaymentResult.success(response(order, payment, SUCCESS, PENDING_SHIPMENT));
    }

    private PaymentResult fail(PaymentRecord payment, RentalOrder order, String reason) {
        int attemptCount = nextAttemptCount(payment);
        if (mapper.markPaymentFailed(payment.getId(), attemptCount, reason) != 1) {
            throw new IllegalStateException("payment failure could not be recorded");
        }
        payment.setStatus(FAILED);
        payment.setAttemptCount(attemptCount);
        payment.setFailureReason(reason);
        return PaymentResult.failure(response(order, payment, FAILED, PENDING_PAYMENT),
                INSUFFICIENT_STOCK, reason);
    }

    private int nextAttemptCount(PaymentRecord payment) {
        int current = payment.getAttemptCount() == null ? 0 : payment.getAttemptCount();
        return Math.max(1, current + (FAILED.equals(payment.getStatus()) ? 1 : 0));
    }

    private PaymentResponse response(RentalOrder order, PaymentRecord payment,
            String paymentStatus, String orderStatus) {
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
