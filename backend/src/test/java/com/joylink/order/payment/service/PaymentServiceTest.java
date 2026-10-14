package com.joylink.order.payment.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import com.joylink.catalog.mapper.InventoryMapper;
import com.joylink.catalog.model.InventoryStock;
import com.joylink.catalog.service.impl.InventoryServiceImpl;
import com.joylink.order.model.OrderItemSnapshot;
import com.joylink.order.model.OrderStatus;
import com.joylink.order.model.RentalOrder;
import com.joylink.order.payment.exception.PaymentRequestConflictException;
import com.joylink.order.payment.mapper.PaymentMapper;
import com.joylink.order.payment.model.PaymentRecord;
import com.joylink.order.payment.model.PaymentRecordType;
import com.joylink.order.payment.model.PaymentStatus;
import com.joylink.order.payment.service.impl.PaymentServiceImpl;
import com.joylink.shared.error.ErrorCode;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PaymentServiceTest {

    @Mock
    private PaymentMapper mapper;
    @Mock private InventoryMapper inventoryMapper;

    @Test
    void successfulPaymentLocksAndDecrementsAllGames() {
        RentalOrder order = order(900L, "JL900");
        when(mapper.findOrderByIdAndUserIdForUpdate(900L, 7L)).thenReturn(order);
        when(mapper.findPaymentForOrder(900L)).thenReturn(null);
        when(mapper.findPaymentByRequestNo("req-1")).thenReturn(null);
        when(mapper.insertPayment(any(PaymentRecord.class))).thenAnswer(invocation -> {
            PaymentRecord value = invocation.getArgument(0);
            value.setId(33L);
            return 1;
        });
        when(mapper.findOrderItemsForPayment(900L)).thenReturn(List.of(item(2L), item(1L)));
        when(inventoryMapper.findInventoryForUpdate(List.of(1L, 2L)))
                .thenReturn(List.of(inventory(1L, 1), inventory(2L, 1)));
        when(inventoryMapper.decrementInventory(1L)).thenReturn(1);
        when(inventoryMapper.decrementInventory(2L)).thenReturn(1);
        when(mapper.markOrderPaid(900L, 7L)).thenReturn(1);
        when(mapper.markPaymentSuccess(33L)).thenReturn(1);

        PaymentResult result = new PaymentServiceImpl(mapper, new InventoryServiceImpl(inventoryMapper)).pay(7L, 900L, "req-1");

        assertThat(result.success()).isTrue();
        assertThat(result.response().paymentStatus()).isEqualTo(PaymentStatus.SUCCESS);
        assertThat(result.response().orderStatus()).isEqualTo(OrderStatus.PENDING_SHIPMENT);
        InOrder orderCalls = inOrder(mapper, inventoryMapper);
        orderCalls.verify(mapper).findOrderByIdAndUserIdForUpdate(900L, 7L);
        orderCalls.verify(mapper).findPaymentForOrder(900L);
        orderCalls.verify(inventoryMapper).findInventoryForUpdate(List.of(1L, 2L));
        orderCalls.verify(inventoryMapper).decrementInventory(1L);
        orderCalls.verify(inventoryMapper).decrementInventory(2L);
        verify(mapper).insertPaymentStatusHistory(900L, 7L, "顾客完成模拟支付");
    }

    @Test
    void repeatedSuccessfulRequestIsIdempotent() {
        RentalOrder order = order(900L, "JL900");
        PaymentRecord payment = payment(33L, 900L, "req-1", PaymentStatus.SUCCESS, 1);
        when(mapper.findOrderByIdAndUserIdForUpdate(900L, 7L)).thenReturn(order);
        when(mapper.findPaymentForOrder(900L)).thenReturn(payment);

        PaymentResult result = new PaymentServiceImpl(mapper, new InventoryServiceImpl(inventoryMapper)).pay(7L, 900L, "req-1");

        assertThat(result.success()).isTrue();
        verify(mapper, never()).findOrderItemsForPayment(900L);
        verify(inventoryMapper, never()).decrementInventory(1L);
        verify(mapper, never()).markOrderPaid(900L, 7L);
    }

    @Test
    void insufficientStockRequestsFailureRecordWithoutChangingOrder() {
        RentalOrder order = order(900L, "JL900");
        when(mapper.findOrderByIdAndUserIdForUpdate(900L, 7L)).thenReturn(order);
        when(mapper.findPaymentForOrder(900L)).thenReturn(null);
        when(mapper.findPaymentByRequestNo("req-1")).thenReturn(null);
        when(mapper.insertPayment(any(PaymentRecord.class))).thenAnswer(invocation -> {
            PaymentRecord value = invocation.getArgument(0);
            value.setId(33L);
            return 1;
        });
        when(mapper.findOrderItemsForPayment(900L)).thenReturn(List.of(item(1L)));
        when(inventoryMapper.findInventoryForUpdate(List.of(1L))).thenReturn(List.of(inventory(1L, 0)));
        when(mapper.markPaymentFailed(33L, 1, "卡带可用库存不足，支付未完成")).thenReturn(1);

        PaymentResult result = new PaymentServiceImpl(mapper, new InventoryServiceImpl(inventoryMapper)).pay(7L, 900L, "req-1");

        assertThat(result.success()).isFalse();
        assertThat(result.failureCode()).isEqualTo(ErrorCode.INSUFFICIENT_STOCK);
        assertThat(result.response().orderStatus()).isEqualTo(OrderStatus.PENDING_PAYMENT);
        verify(inventoryMapper, never()).decrementInventory(1L);
        verify(mapper, never()).markOrderPaid(900L, 7L);
    }

    @Test
    void sameRequestCanRetryAfterFailedAttempt() {
        RentalOrder order = order(900L, "JL900");
        PaymentRecord payment = payment(33L, 900L, "req-1", PaymentStatus.FAILED, 1);
        when(mapper.findOrderByIdAndUserIdForUpdate(900L, 7L)).thenReturn(order);
        when(mapper.findPaymentForOrder(900L)).thenReturn(payment);
        when(mapper.findOrderItemsForPayment(900L)).thenReturn(List.of(item(1L)));
        when(inventoryMapper.findInventoryForUpdate(List.of(1L))).thenReturn(List.of(inventory(1L, 1)));
        when(inventoryMapper.decrementInventory(1L)).thenReturn(1);
        when(mapper.markOrderPaid(900L, 7L)).thenReturn(1);
        when(mapper.markPaymentSuccess(33L)).thenReturn(1);

        PaymentResult result = new PaymentServiceImpl(mapper, new InventoryServiceImpl(inventoryMapper)).pay(7L, 900L, "req-1");

        assertThat(result.success()).isTrue();
        verify(mapper).markPaymentSuccess(33L);
    }

    @Test
    void anotherRequestNumberForTheSameOrderIsRejected() {
        when(mapper.findOrderByIdAndUserIdForUpdate(900L, 7L)).thenReturn(order(900L, "JL900"));
        when(mapper.findPaymentForOrder(900L)).thenReturn(payment(33L, 900L, "req-1", PaymentStatus.FAILED, 1));

        assertThatThrownBy(() -> new PaymentServiceImpl(mapper, new InventoryServiceImpl(inventoryMapper)).pay(7L, 900L, "req-2"))
                .isInstanceOf(PaymentRequestConflictException.class);
    }

    private RentalOrder order(long id, String number) {
        RentalOrder value = new RentalOrder();
        value.setId(id);
        value.setOrderNo(number);
        value.setUserId(7L);
        value.setStatus(OrderStatus.PENDING_PAYMENT);
        value.setPayableAmount(new BigDecimal("164.00"));
        return value;
    }

    private PaymentRecord payment(long id, long orderId, String requestNo, PaymentStatus status, int attempts) {
        PaymentRecord value = new PaymentRecord();
        value.setId(id);
        value.setOrderId(orderId);
        value.setRecordType(PaymentRecordType.PAYMENT);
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

    private InventoryStock inventory(long gameId, int available) {
        InventoryStock value = new InventoryStock();
        value.setGameId(gameId);
        value.setAvailableQuantity(available);
        value.setVersion(0);
        return value;
    }
}
