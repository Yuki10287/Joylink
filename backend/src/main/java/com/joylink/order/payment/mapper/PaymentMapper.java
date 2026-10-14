package com.joylink.order.payment.mapper;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.joylink.order.model.OrderItemSnapshot;
import com.joylink.order.model.OrderStatusHistory;
import com.joylink.order.model.RentalOrder;
import com.joylink.order.payment.mapper.model.PaymentInventoryRow;
import com.joylink.order.payment.model.PaymentRecord;

/** 模拟支付的订单、支付记录和库存原子更新边界。 */
@Mapper
public interface PaymentMapper {

    String findRequestNoForOwner(@Param("orderId") long orderId, @Param("userId") long userId);

    RentalOrder findOrderByIdAndUserIdForUpdate(@Param("orderId") long orderId,
            @Param("userId") long userId);

    PaymentRecord findPaymentForOrder(@Param("orderId") long orderId);

    PaymentRecord findPaymentByRequestNo(@Param("requestNo") String requestNo);

    int insertPayment(PaymentRecord payment);

    List<OrderItemSnapshot> findOrderItemsForPayment(@Param("orderId") long orderId);

    List<PaymentInventoryRow> findInventoryForUpdate(@Param("gameIds") List<Long> gameIds);

    int decrementInventory(@Param("gameId") long gameId);

    int markOrderPaid(@Param("orderId") long orderId, @Param("userId") long userId);

    int markPaymentFailed(@Param("paymentId") long paymentId,
            @Param("attemptCount") int attemptCount,
            @Param("failureReason") String failureReason);

    int markPaymentSuccess(@Param("paymentId") long paymentId);

    int insertPaymentStatusHistory(@Param("orderId") long orderId,
            @Param("userId") long userId,
            @Param("reason") String reason);
}
