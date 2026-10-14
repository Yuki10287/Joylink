package com.joylink.order.payment.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.joylink.order.model.OrderItemSnapshot;
import com.joylink.order.model.RentalOrder;
import com.joylink.order.payment.exception.PaymentRequestConflictException;
import com.joylink.order.payment.mapper.PaymentMapper;
import com.joylink.order.payment.mapper.model.PaymentInventoryRow;
import com.joylink.order.payment.model.PaymentRecord;

@ExtendWith(MockitoExtension.class)
class PaymentServiceTest {

    @Mock
    private PaymentMapper mapper;

    @Test
    void successfulPaymentLocksAndDecrementsAllGames() {
        RentalOrder order = order(900L, "JL900");
        when(mapper.findOrderByIdAndUserIdForUpdate(900L, 7L)).thenReturn(order);
        when(mapper.findPaymentForUpdate(900L)).thenReturn(null);
        when(mapper.findPaymentByRequestNoForUpdate("req-1")).thenReturn(null);
        when(mapper.insertPayment(any(PaymentRecord.class))).thenAnswer(invocation -> {
            PaymentRecord value = invocation.getArgument(0);
            value.setId(33L);
            return 1;
        });
        when(mapper.findOrderItemsForPayment(900L)).thenReturn(List.of(item(2L), item(1L)));
        when(mapper.findInventoryForUpdate(List.of(1L, 2L)))
                .thenReturn(List.of(inventory(1L, 1), inventory(2L, 1)));
        when(mapper.decrementInventory(1L)).thenReturn(1);
        when(mapper.decrementInventory(2L)).thenReturn(1);
        when(mapper.markOrderPaid(900L, 7L)).thenReturn(1);
        when(mapper.markPaymentSuccess(33L)).thenReturn(1);

        PaymentResult result = new PaymentService(mapper).pay(7L, 900L, "req-1");

        assertThat(result.success()).isTrue();
        assertThat(result.response().paymentStatus()).isEqualTo("SUCCESS");
        assertThat(result.response().orderStatus()).isEqualTo("PENDING_SHIPMENT");
        InOrder orderCalls = inOrder(mapper);
        orderCalls.verify(mapper).findOrderByIdAndUserIdForUpdate(900L, 7L);
        orderCalls.verify(mapper).findPaymentForUpdate(900L);
        orderCalls.verify(mapper).findInventoryForUpdate(List.of(1L, 2L));
        orderCalls.verify(mapper).decrementInventory(1L);
        orderCalls.verify(mapper).decrementInventory(2L);
        verify(mapper).insertPaymentStatusHistory(900L, 7L, "顾客完成模拟支付");
    }

    @Test
    void repeatedSuccessfulRequestIsIdempotent() {
        RentalOrder order = order(900L, "JL900");
        PaymentRecord payment = payment(33L, 900L, "req-1", "SUCCESS", 1);
        when(mapper.findOrderByIdAndUserIdForUpdate(900L, 7L)).thenReturn(order);
        when(mapper.findPaymentForUpdate(900L)).thenReturn(payment);

        PaymentResult result = new PaymentService(mapper).pay(7L, 900L, "req-1");

        assertThat(result.success()).isTrue();
        verify(mapper, never()).findOrderItemsForPayment(900L);
        verify(mapper, never()).decrementInventory(1L);
        verify(mapper, never()).markOrderPaid(900L, 7L);
    }

    @Test
    void insufficientStockCommitsFailedAttemptWithoutChangingOrder() {
        RentalOrder order = order(900L, "JL900");
        when(mapper.findOrderByIdAndUserIdForUpdate(900L, 7L)).thenReturn(order);
        when(mapper.findPaymentForUpdate(900L)).thenReturn(null);
        when(mapper.findPaymentByRequestNoForUpdate("req-1")).thenReturn(null);
        when(mapper.insertPayment(any(PaymentRecord.class))).thenAnswer(invocation -> {
            PaymentRecord value = invocation.getArgument(0);
            value.setId(33L);
            return 1;
        });
        when(mapper.findOrderItemsForPayment(900L)).thenReturn(List.of(item(1L)));
        when(mapper.findInventoryForUpdate(List.of(1L))).thenReturn(List.of(inventory(1L, 0)));
        when(mapper.markPaymentFailed(33L, 1, "卡带可用库存不足，支付未完成")).thenReturn(1);

        PaymentResult result = new PaymentService(mapper).pay(7L, 900L, "req-1");

        assertThat(result.success()).isFalse();
        assertThat(result.failureCode()).isEqualTo("INSUFFICIENT_STOCK");
        assertThat(result.response().orderStatus()).isEqualTo("PENDING_PAYMENT");
        verify(mapper, never()).decrementInventory(1L);
        verify(mapper, never()).markOrderPaid(900L, 7L);
    }

    @Test
    void sameRequestCanRetryAfterFailedAttempt() {
        RentalOrder order = order(900L, "JL900");
        PaymentRecord payment = payment(33L, 900L, "req-1", "FAILED", 1);
        when(mapper.findOrderByIdAndUserIdForUpdate(900L, 7L)).thenReturn(order);
        when(mapper.findPaymentForUpdate(900L)).thenReturn(payment);
        when(mapper.findOrderItemsForPayment(900L)).thenReturn(List.of(item(1L)));
        when(mapper.findInventoryForUpdate(List.of(1L))).thenReturn(List.of(inventory(1L, 1)));
        when(mapper.decrementInventory(1L)).thenReturn(1);
        when(mapper.markOrderPaid(900L, 7L)).thenReturn(1);
        when(mapper.markPaymentSuccess(33L)).thenReturn(1);

        PaymentResult result = new PaymentService(mapper).pay(7L, 900L, "req-1");

        assertThat(result.success()).isTrue();
        verify(mapper).markPaymentSuccess(33L);
    }

    @Test
    void anotherRequestNumberForTheSameOrderIsRejected() {
        when(mapper.findOrderByIdAndUserIdForUpdate(900L, 7L)).thenReturn(order(900L, "JL900"));
        when(mapper.findPaymentForUpdate(900L)).thenReturn(payment(33L, 900L, "req-1", "FAILED", 1));

        assertThatThrownBy(() -> new PaymentService(mapper).pay(7L, 900L, "req-2"))
                .isInstanceOf(PaymentRequestConflictException.class);
    }

    private RentalOrder order(long id, String number) {
        RentalOrder value = new RentalOrder();
        value.setId(id);
        value.setOrderNo(number);
        value.setUserId(7L);
        value.setStatus("PENDING_PAYMENT");
        value.setPayableAmount(new BigDecimal("164.00"));
        return value;
    }

    private PaymentRecord payment(long id, long orderId, String requestNo, String status, int attempts) {
        PaymentRecord value = new PaymentRecord();
        value.setId(id);
        value.setOrderId(orderId);
        value.setRecordType("PAYMENT");
        value.setRequestNo(requestNo);
        value.setStatus(status);
        value.setAmount(new BigDecimal("164.00"));
        value.setAttemptCount(attempts);
        return value;
    }

    private OrderItemSnapshot item(long gameId) {
        OrderItemSnapshot value = new OrderItemSnapshot();
        value.setGameId(gameId);
        return value;
    }

    private PaymentInventoryRow inventory(long gameId, int available) {
        PaymentInventoryRow value = new PaymentInventoryRow();
        value.setGameId(gameId);
        value.setAvailableQuantity(available);
        value.setVersion(0);
        return value;
    }
}
