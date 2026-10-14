package com.joylink.order.payment.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.joylink.order.model.OrderItemSnapshot;
import com.joylink.order.model.RentalOrder;
import com.joylink.order.payment.model.PaymentRecord;
import com.joylink.order.payment.model.PaymentRecordType;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** 模拟支付的订单、支付记录和库存原子更新边界。 */
@Mapper
public interface PaymentMapper extends BaseMapper<PaymentRecord> {

    String findRequestNoForOwner(@Param("orderId") long orderId, @Param("userId") long userId);

    RentalOrder findOrderByIdAndUserIdForUpdate(@Param("orderId") long orderId,
            @Param("userId") long userId);

    default PaymentRecord findPaymentForOrder(long orderId) {
        return selectOne(Wrappers.<PaymentRecord>lambdaQuery().eq(PaymentRecord::getOrderId, orderId)
                .eq(PaymentRecord::getRecordType, PaymentRecordType.PAYMENT));
    }

    default PaymentRecord findPaymentByRequestNo(String requestNo) {
        return selectOne(Wrappers.<PaymentRecord>lambdaQuery().eq(PaymentRecord::getRequestNo, requestNo));
    }

    default int insertPayment(PaymentRecord payment) { return insert(payment); }

    List<OrderItemSnapshot> findOrderItemsForPayment(@Param("orderId") long orderId);

    int markOrderPaid(@Param("orderId") long orderId, @Param("userId") long userId);

    int markPaymentFailed(@Param("paymentId") long paymentId,
            @Param("attemptCount") int attemptCount,
            @Param("failureReason") String failureReason);

    int markPaymentSuccess(@Param("paymentId") long paymentId);

    int insertPaymentStatusHistory(@Param("orderId") long orderId,
            @Param("userId") long userId,
            @Param("reason") String reason);
}
